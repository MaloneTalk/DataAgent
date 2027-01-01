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
 */

import readline from 'node:readline';
import { CliError, ExitCode } from './errors.js';

type WritableInterface = readline.Interface & {
  _writeToOutput?: (text: string) => void;
};

const TOKEN_PREFIX_LENGTH = 12;

export interface LoginInput {
  baseUrl: string;
  token: string;
}

export function maskToken(token: string): string {
  return `${token.slice(0, Math.min(TOKEN_PREFIX_LENGTH, token.length))}...`;
}

export async function promptLogin(
  currentBaseUrl: string,
  currentToken?: string,
): Promise<LoginInput> {
  const baseUrlAnswer = await promptLine(`Base URL [${currentBaseUrl}]: `);
  const baseUrl = baseUrlAnswer.trim() || currentBaseUrl;
  const token = await promptPat(currentToken);
  return { baseUrl, token };
}

export async function promptToken(): Promise<string> {
  if (!process.stdin.isTTY) {
    throw new CliError(
      ExitCode.Usage,
      'TOKEN_REQUIRED',
      'No PAT provided. Use --token or DATAAGENT_TOKEN in non-interactive mode.',
    );
  }
  return promptPat();
}

function promptPat(currentToken?: string): Promise<string> {
  const label = currentToken
    ? `Input PAT [${maskToken(currentToken)}] (Enter to keep): `
    : 'Input PAT: ';
  return promptSecret(label).then(answer => {
    const token = answer.trim() || currentToken?.trim() || '';
    if (!token) {
      throw new CliError(ExitCode.Usage, 'TOKEN_REQUIRED', 'PAT must not be empty.');
    }
    return token;
  });
}

function promptLine(label: string): Promise<string> {
  return new Promise(resolve => {
    const rl = readline.createInterface({
      input: process.stdin,
      output: process.stdout,
    });
    rl.question(label, answer => {
      rl.close();
      resolve(answer);
    });
  });
}

/** 在交互式 TTY 中读取敏感输入；无 TTY 时明确失败，避免阻塞 Agent 进程。 */
export async function promptHiddenLine(label: string): Promise<string> {
  if (!process.stdin.isTTY) {
    throw new CliError(
      ExitCode.Usage,
      'SECOND_FACTOR_INTERACTIVE_UNAVAILABLE',
      'No interactive terminal is available for second-factor input.',
    );
  }
  return promptSecret(label);
}

function promptSecret(label: string): Promise<string> {
  return new Promise(resolve => {
    const rl = readline.createInterface({
      input: process.stdin,
      output: process.stdout,
      terminal: true,
    });
    const writable = rl as WritableInterface;
    const originalWrite = writable._writeToOutput;
    // 只保留 readline 首次输出的提示文本，输入字符和回车回显全部丢弃。
    writable._writeToOutput = function (text: string) {
      if (text === label && originalWrite) {
        originalWrite.call(this, text);
      }
    };

    rl.question(label, answer => {
      writable._writeToOutput = originalWrite;
      rl.close();
      process.stdout.write('\n');
      resolve(answer);
    });
  });
}
