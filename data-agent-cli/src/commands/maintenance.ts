/*
 * Copyright (C) 2026 github.com/MaloneTalk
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
import { loadConfig } from '../config/store.js';
import { CliError, ExitCode } from '../errors.js';
import { readInput } from '../input.js';
import type { CallOptions, CommonOptions } from '../options.js';
import {
  isJsonMode,
  printCliOperation,
  printCliOperations,
  printJson,
  printText,
} from '../output.js';
import { addCommonOptions, createPublicClient, createRuntime } from './common.js';

export function registerMaintenanceCommands(program: Command): void {
  const maintenance = program
    .command('maintenance')
    .description('Discover and call semantic maintenance operations');

  const skill = maintenance
    .command('skill')
    .description('Print the semantic maintenance guide')
    .option('--base-url <url>', 'DataAgent base URL')
    .option('--timeout <seconds>', 'request timeout in seconds')
    .option('--verbose', 'print request details to stderr');
  skill.action(async () => {
    const options = skill.opts<CommonOptions>();
    const config = await loadConfig();
    const client = await createPublicClient(options, config);
    const result = await client.maintenanceSkill();
    printText(result.content.trim());
  });

  const list = addCommonOptions(
    maintenance.command('list').description('List available maintenance operations'),
  );
  list.action(async () => {
    const options = list.opts<CommonOptions>();
    const runtime = await createRuntime(options);
    const result = await runtime.client.listMaintenanceOperations();
    if (isJsonMode(options.json)) {
      printJson(result);
    } else {
      printCliOperations(result);
    }
  });

  const describe = addCommonOptions(
    maintenance.command('describe <name>').description('Show a maintenance operation definition'),
  );
  describe.action(async (name: string) => {
    const options = describe.opts<CommonOptions>();
    const runtime = await createRuntime(options);
    const result = await runtime.client.describeMaintenanceOperation(name);
    if (!result) {
      throw new CliError(ExitCode.Usage, 'OPERATION_NOT_FOUND', `Unknown operation: ${name}`);
    }
    if (isJsonMode(options.json)) {
      printJson(result);
    } else {
      printCliOperation(result);
    }
  });

  const call = addCommonOptions(
    maintenance.command('call <name>').description('Call a maintenance operation with JSON input'),
  );
  call.requiredOption('--input <json>', 'JSON object, @file, or - for stdin');
  call.addHelpText(
    'after',
    [
      '',
      'Read the operation definition first with `maintenance describe <name>`.',
      'Write operations are side-effecting: confirm the change with the user before calling.',
      'Do not pass credentials in shell history; prefer --input @file or --input -.',
    ].join('\n'),
  );
  call.action(async (name: string) => {
    const options = call.opts<CallOptions>();
    const runtime = await createRuntime(options);
    const input = await readInput(options.input);
    const result = await runtime.client.callMaintenanceOperation(name, input);
    printJson(result);
  });
}
