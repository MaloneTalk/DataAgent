/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 */

import { spawn } from 'node:child_process';
import type {
  SecondFactorChallenge,
  SecondFactorContext,
  SecondFactorHandler,
  StepUpToken,
} from '../client/DataAgentClient.js';
import { CliError, ExitCode } from '../errors.js';
import { promptHiddenLine } from '../prompt.js';

const POLL_INTERVAL_MS = 1500;
const MAX_WAIT_MS = 120000;

/** CLI 默认二次验证处理器：TTY 输入 TOTP/恢复码，无 TTY 或 Passkey 走浏览器验证会话。 */
export function createCliSecondFactorHandler(): SecondFactorHandler {
  let current: StepUpToken | undefined;

  function getStepUpToken(): StepUpToken | undefined {
    if (current && new Date(current.expiresAt).getTime() > Date.now()) {
      return current;
    }
    return undefined;
  }

  async function acquire(
    challenge: SecondFactorChallenge,
    context: SecondFactorContext,
  ): Promise<StepUpToken | null> {
    if (challenge.errorCode === 'SECOND_FACTOR_SETUP_REQUIRED') {
      throw new CliError(
        ExitCode.Auth,
        challenge.errorCode,
        challenge.message ?? 'Second-factor authentication must be configured first.',
        challenge.hint ??
          'Bind TOTP or Passkey in the Web profile before performing this operation.',
      );
    }
    const status = await context.client
      .getSecondFactorStatus(context.signal)
      .catch(() => undefined);
    const canUseCode = Boolean(status?.totpEnabled);
    if (process.stdin.isTTY && (canUseCode || !status)) {
      return promptCode(challenge, context);
    }
    return verifyInBrowser(challenge, context);
  }

  async function promptCode(
    challenge: SecondFactorChallenge,
    context: SecondFactorContext,
  ): Promise<StepUpToken> {
    const code = (
      await promptHiddenLine('Enter 6-digit TOTP code (empty to cancel): ').catch(error => {
        throw error instanceof CliError
          ? error
          : new CliError(
              ExitCode.Auth,
              'SECOND_FACTOR_INTERACTIVE_UNAVAILABLE',
              'Unable to read second-factor code.',
              challenge.hint,
            );
      })
    ).trim();
    if (!code) {
      throw new CliError(
        ExitCode.Auth,
        'SECOND_FACTOR_CANCELLED',
        'Second-factor verification was cancelled.',
      );
    }
    if (!/^\d{6}$/.test(code)) {
      throw new CliError(
        ExitCode.Auth,
        'SECOND_FACTOR_CODE_INVALID',
        'Enter the 6-digit TOTP code from your authenticator app.',
        challenge.hint,
      );
    }
    const token = await context.client.verifyTotp(code, context.signal);
    current = token;
    return token;
  }

  async function verifyInBrowser(
    challenge: SecondFactorChallenge,
    context: SecondFactorContext,
  ): Promise<StepUpToken> {
    const session = await context.client.createSecondFactorVerificationSession(
      { toolName: challenge.toolName },
      context.signal,
    );
    const url = context.client.resolveUrl(session.verificationUrl);
    process.stderr.write(
      `\nSecond-factor verification required.\nOpen: ${url}\nUser code: ${session.userCode}\n`,
    );
    openBrowser(url);
    const deadline = Math.min(new Date(session.expiresAt).getTime(), Date.now() + MAX_WAIT_MS);
    while (Date.now() < deadline) {
      if (context.signal?.aborted) {
        throw new CliError(
          ExitCode.Network,
          'ABORTED',
          'Second-factor verification was cancelled.',
        );
      }
      const status = await context.client.pollSecondFactorVerificationSession(
        session.verificationId,
        session.pollSecret,
        context.signal,
      );
      if (status.stepUp) {
        current = status.stepUp;
        return status.stepUp;
      }
      if (status.status !== 'PENDING' && status.status !== 'APPROVED') {
        break;
      }
      await new Promise(resolve => setTimeout(resolve, POLL_INTERVAL_MS));
    }
    throw new CliError(
      ExitCode.Auth,
      'SECOND_FACTOR_INTERACTIVE_UNAVAILABLE',
      'Timed out waiting for browser second-factor verification.',
      challenge.hint,
    );
  }

  function openBrowser(url: string): void {
    try {
      const command =
        process.platform === 'darwin' ? 'open' : process.platform === 'win32' ? 'cmd' : 'xdg-open';
      const args = process.platform === 'win32' ? ['/c', 'start', '', url] : [url];
      const child = spawn(command, args, { detached: true, stdio: 'ignore' });
      child.on('error', () => {});
      child.unref();
    } catch {
      // 无法自动打开浏览器时保留打印的 URL，由用户在另一设备完成验证。
    }
  }

  return { getStepUpToken, acquire };
}
