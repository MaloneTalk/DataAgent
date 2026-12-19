/*
 * Copyright (C) 2026 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

import { CliError, ExitCode } from '@malone-talk/data-agent-cli';
import type { CliOperationVo } from '@malone-talk/data-agent-cli';
import type { Context } from '@deepseek-ai/cordis';
import { resolveConfig, type Config } from './config.js';
import { createDynamicTools } from './dynamic-tools.js';
import { DataAgentError } from './errors.js';
import { DataAgentService } from './service.js';
import { createDataAgentSkill } from './skill.js';
import { createStaticTools } from './tools.js';

export { Config } from './config.js';
export { DataAgentError } from './errors.js';

export const name = 'data-agent';

export const inject = ['tools', 'skills', 'fs', 'workingDirectory'];

export async function apply(ctx: Context, config: Config): Promise<void> {
  const service = new DataAgentService(resolveConfig(config));
  const queryCatalog = await service.listTools();
  const [maintenanceCatalog, serverGuide] = await Promise.all([
    loadMaintenanceOperations(ctx, service),
    service.skill(),
  ]);
  const { tools, writeOperations, rewriteText } = createDynamicTools(
    service,
    queryCatalog,
    maintenanceCatalog,
  );
  const staticTools = createStaticTools(ctx, service);

  for (const tool of [...staticTools, ...tools]) {
    ctx.tools.register(tool);
  }

  if (writeOperations.size > 0) {
    ctx.on('tools/pre-execute', async (exec, next) => {
      const operationName = writeOperations.get(exec.name);
      if (operationName) {
        return {
          kind: 'ask',
          reason: `DataAgent semantic maintenance operation "${operationName}" modifies data and requires approval.`,
        };
      }
      return next();
    });
  }

  ctx.skills.register(
    createDataAgentSkill({
      serverGuide,
      rewriteText,
      maintenanceOperations: maintenanceCatalog.map(operation => ({
        name: operation.name,
        readOnly: operation.readOnly,
      })),
    }),
  );
}

async function loadMaintenanceOperations(
  ctx: Context,
  service: DataAgentService,
): Promise<CliOperationVo[]> {
  try {
    return await service.listMaintenanceOperations();
  } catch (error) {
    if (
      error instanceof DataAgentError &&
      error.cause instanceof CliError &&
      error.cause.exitCode === ExitCode.Auth
    ) {
      ctx
        .logger('data-agent')
        .warn('DataAgent PAT lacks semantic maintenance scope; maintenance tools are disabled.');
      return [];
    }
    throw error;
  }
}
