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
import { exitCodeOf, toErrorPayload } from '../errors.js';
import type { CommonOptions } from '../options.js';
import { CLI_SKILL_PREFIX, CLI_SKILL_SUFFIX } from '../skill/guide.js';
import { createPublicClient } from './common.js';

export function registerSkillCommand(program: Command): void {
  const skill = program
    .command('skill')
    .description('Print the agent guide for data query workflows')
    .option('--base-url <url>', 'DataAgent base URL')
    .option('--timeout <seconds>', 'request timeout in seconds')
    .option('--verbose', 'print request details to stderr');
  skill.action(async () => {
    const options = skill.opts<CommonOptions>();
    writeSection(CLI_SKILL_PREFIX);
    try {
      const client = await createPublicClient(options);
      const result = await client.skill();
      writeSection(result.content);
      writeSection(CLI_SKILL_SUFFIX);
    } catch (error) {
      const payload = toErrorPayload(error);
      writeSection(
        `> 服务端问数指南暂不可用（${payload.errorCode}: ${payload.message}）。` +
          '请检查网络连接和 Base URL 配置，或执行 `data-agent-cli auth login` 检查登录状态；' +
          '如仍无法恢复，请联系管理员。',
      );
      process.exitCode = exitCodeOf(error);
    }
  });
}

function writeSection(text: string): void {
  const trimmed = text.trim();
  if (trimmed) {
    process.stdout.write(`${trimmed}\n\n`);
  }
}
