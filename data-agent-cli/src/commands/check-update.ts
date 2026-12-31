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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

import type { Command } from 'commander';
import { CliError, ExitCode, toErrorPayload } from '../errors.js';
import type { CommonOptions } from '../options.js';
import { isJsonMode, printJson, printText } from '../output.js';
import { getUpdateInfo, meetsServerMinimum } from '../update-check.js';
import { VERSION } from '../version.js';
import { addCommonOptions, createPublicClient } from './common.js';

interface CheckUpdateResult {
  currentVersion: string;
  latestVersion: string | null;
  updateAvailable: boolean;
  serverReachable: boolean;
  serverMinVersion: string | null;
  serverSupportsCurrentCli: boolean | null;
  serverFeatures: string[];
  serverError: { errorCode: string; message: string } | null;
}

export function registerCheckUpdateCommand(program: Command): void {
  const command = addCommonOptions(
    program
      .command('check-update')
      .description('Check npm latest CLI version and server compatibility'),
  );
  command.action(async () => {
    const options = command.opts<CommonOptions>();
    const result = await collectStatus(options);
    if (isJsonMode(options.json)) {
      printJson(result);
    } else {
      printText(formatStatus(result));
    }
    if (result.serverSupportsCurrentCli === false) {
      process.exitCode = ExitCode.Usage;
    } else if (!result.serverReachable) {
      process.exitCode = ExitCode.Network;
    }
  });
}

async function collectStatus(options: CommonOptions): Promise<CheckUpdateResult> {
  const update = await getUpdateInfo({ force: true });
  const result: CheckUpdateResult = {
    currentVersion: VERSION,
    latestVersion: update.latestVersion ?? null,
    updateAvailable: update.updateAvailable,
    serverReachable: false,
    serverMinVersion: null,
    serverSupportsCurrentCli: null,
    serverFeatures: [],
    serverError: null,
  };
  try {
    const client = await createPublicClient(options);
    const meta = await client.meta();
    result.serverReachable = true;
    result.serverMinVersion = typeof meta.minVersion === 'string' ? meta.minVersion : null;
    result.serverSupportsCurrentCli = result.serverMinVersion
      ? meetsServerMinimum(VERSION, result.serverMinVersion)
      : null;
    result.serverFeatures = Array.isArray(meta.features) ? meta.features : [];
  } catch (error) {
    if (
      error instanceof CliError &&
      (error.errorCode === 'HTTP_404' || error.errorCode === 'RESOURCE_NOT_FOUND')
    ) {
      result.serverReachable = true;
      result.serverError = null;
    } else {
      result.serverError = toErrorPayload(error);
    }
  }
  return result;
}

function formatStatus(result: CheckUpdateResult): string {
  const lines = [
    `Current CLI: ${result.currentVersion}`,
    result.latestVersion ? `Latest npm: ${result.latestVersion}` : 'Latest npm: unavailable',
    result.updateAvailable
      ? 'Update available: yes. Run: npm install -g @malone-talk/data-agent-cli@latest'
      : 'Update available: no',
    result.serverMinVersion
      ? `Server minimum CLI: ${result.serverMinVersion}`
      : 'Server minimum CLI: unknown',
    result.serverSupportsCurrentCli === null
      ? 'Server supports current CLI: unknown'
      : `Server supports current CLI: ${result.serverSupportsCurrentCli ? 'yes' : 'no'}`,
  ];
  if (result.serverError) {
    lines.push(
      `Server check failed: ${result.serverError.errorCode}: ${result.serverError.message}`,
    );
  } else if (result.serverMinVersion === null && result.serverReachable) {
    lines.push('Server metadata is unavailable; the server may be an older version.');
  }
  if (result.serverSupportsCurrentCli === false) {
    lines.push(
      'Current CLI is no longer supported by the server. Upgrade required: ' +
        'npm install -g @malone-talk/data-agent-cli@latest',
    );
  }
  return lines.join('\n');
}
