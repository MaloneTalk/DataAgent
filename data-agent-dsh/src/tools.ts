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

import type { Context } from '@deepseek-ai/cordis';
import { ToolArgsError, defineTool } from '@deepseek-ai/dsh-tools';
import type { ToolDefinition } from '@deepseek-ai/dsh-tools';
import type {} from '@deepseek-ai/dsh-fs';
import type {} from '@deepseek-ai/dsh-working-directory';
import { CONFIRM_METRIC_TOOL, EXPORT_RESULT_TOOL } from './tool-output.js';
import type { DataAgentService } from './service.js';

const EXPORT_RESULT_OUTPUT = {
  schema: {
    type: 'object',
    additionalProperties: false,
    properties: {
      resultId: { type: 'string' },
      path: { type: 'string' },
      bytes: { type: 'integer' },
    },
  },
  render: (
    _args: unknown,
    value: { readonly resultId: string; readonly path: string; readonly bytes: number },
  ) => [
    {
      type: 'text' as const,
      text: `Exported result ${value.resultId} to ${value.path} (${value.bytes} bytes).`,
    },
  ],
} as const;

export function createStaticTools(ctx: Context, service: DataAgentService): ToolDefinition[] {
  return [
    defineTool({
      name: CONFIRM_METRIC_TOOL,
      description:
        '记录用户明确选择的指标 key。仅在用户从 dataagent_get_metric_caliber 返回的候选中明确选定后调用；调用后需重新使用 dataagent_get_metric_caliber（metric_key）读取至 RESOLVED 才能执行查询。',
      host: 'independent',
      parameters: {
        metric_key: {
          type: 'string',
          required: true,
          description: '用户明确选择的指标稳定 key。',
        },
      },
      output: {
        schema: {
          type: 'object',
          additionalProperties: false,
          properties: {
            confirmed: { type: 'boolean' },
          },
        },
        render: (_args, value) => [
          {
            type: 'text',
            text: value.confirmed
              ? 'Metric choice confirmed. Query dataagent_get_metric_caliber with metric_key to continue.'
              : 'Metric candidates changed. Query dataagent_get_metric_caliber and ask the user to choose again.',
          },
        ],
      },
      async execute(args, exec) {
        return { confirmed: await service.confirmMetricChoice(args.metric_key, exec) };
      },
    }),
    defineTool({
      name: EXPORT_RESULT_TOOL,
      description:
        '按 result_id 导出当前会话未截断的结果快照为 CSV 并写入工作区文件。必须沿用产生该 result_id 的同一会话；truncated=true 的快照会被拒绝。不重新执行 SQL，不把 CSV 内容打印到对话。',
      host: 'independent',
      parameters: {
        result_id: {
          type: 'string',
          required: true,
          description: 'dataagent_preview_data 返回的未截断 Result ID。',
        },
        output_path: {
          type: 'string',
          required: true,
          description: '输出 CSV 路径；相对路径基于当前会话工作目录。',
        },
      },
      output: EXPORT_RESULT_OUTPUT,
      async execute(args, exec) {
        const agent = exec.agent;
        if (!agent) {
          throw new ToolArgsError(['dataagent_export_result requires an active Agent session']);
        }
        const cwd = ctx.workingDirectory.get(agent.session);
        const target = await ctx.fs.resolve(args.output_path, { cwd, signal: exec.signal });
        let bytes = 0;
        await service.exportResult(
          args.result_id,
          async response => {
            const data = new Uint8Array(await response.arrayBuffer());
            bytes = data.byteLength;
            await ctx.fs.writeBytes(target, data, undefined, exec.signal);
          },
          exec,
        );
        return { resultId: args.result_id, path: ctx.fs.processPath(target), bytes };
      },
    }),
  ];
}
