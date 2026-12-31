/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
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
import type { AgentToolVo, CliOperationVo } from '@malone-talk/data-agent-cli';
import type { Context } from '@deepseek-ai/cordis';
import type {} from '@deepseek-ai/cordis-plugin-loader';
import type { Config } from './config.js';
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
  const service = new DataAgentService(config);
  const writeOperations = new Map<string, string>();
  let disposeDynamicCatalog: (() => void) | undefined;

  const clearCatalog = (): void => {
    disposeDynamicCatalog?.();
    disposeDynamicCatalog = undefined;
    writeOperations.clear();
  };

  ctx.effect(() => () => clearCatalog(), 'data-agent: catalog cleanup');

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

  const staticTools = createStaticTools(ctx, service);
  for (const tool of staticTools) {
    ctx.tools.register(tool);
  }

  let refreshing = false;
  let refreshAgain = false;
  const refreshCatalog = async (): Promise<void> => {
    if (refreshing) {
      refreshAgain = true;
      return;
    }
    refreshing = true;
    try {
      do {
        refreshAgain = false;
        await discoverCatalog(
          service,
          ctx,
          writeOperations,
          dispose => {
            disposeDynamicCatalog = dispose;
          },
          clearCatalog,
        );
      } while (refreshAgain);
    } finally {
      refreshing = false;
    }
  };

  ctx.on('loader/volatile-update', () => {
    void refreshCatalog();
  });

  await refreshCatalog();
}

async function discoverCatalog(
  service: DataAgentService,
  ctx: Context,
  writeOperations: Map<string, string>,
  setDispose: (dispose: (() => void) | undefined) => void,
  clearCatalog: () => void,
): Promise<void> {
  let queryCatalog: AgentToolVo[];
  try {
    queryCatalog = await service.listTools();
  } catch (error) {
    clearCatalog();
    logUnavailable(ctx, error);
    return;
  }

  const [maintenanceCatalog, serverGuide] = await Promise.all([
    loadMaintenanceOperations(ctx, service).catch(error => {
      logUnavailable(ctx, error);
      return [];
    }),
    service.skill().catch(error => {
      logUnavailable(ctx, error);
      return '';
    }),
  ]);
  const {
    tools,
    writeOperations: nextWriteOperations,
    maintenanceOperations,
  } = createDynamicTools(service, queryCatalog, maintenanceCatalog);

  clearCatalog();
  const disposers: (() => void)[] = [];
  for (const tool of tools) {
    disposers.push(ctx.tools.register(tool));
  }
  if (serverGuide) {
    disposers.push(
      ctx.skills.register(
        createDataAgentSkill({
          serverGuide,
          maintenanceOperations,
        }),
      ),
    );
  }
  for (const [name, operation] of nextWriteOperations) {
    writeOperations.set(name, operation);
  }
  setDispose(() => {
    for (const dispose of disposers.reverse()) {
      dispose();
    }
  });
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

function logUnavailable(ctx: Context, error: unknown): void {
  const message = error instanceof Error ? error.message : String(error);
  ctx
    .logger('data-agent')
    .warn(`DataAgent plugin is not available; configure it in the plugin page: ${message}`);
}
