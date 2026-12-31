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

import { createWriteStream, type WriteStream } from 'node:fs';
import { rename, rm, stat } from 'node:fs/promises';
import { once } from 'node:events';
import { finished } from 'node:stream/promises';
import type { Command } from 'commander';
import type { DataAgentClient } from '../client/DataAgentClient.js';
import { CliError, ExitCode } from '../errors.js';
import type { CommonOptions } from '../options.js';
import { isJsonMode, printJson, printText } from '../output.js';
import { addCommonOptions, createRuntime } from './common.js';

interface ExportResultOptions extends CommonOptions {
  output: string;
}

interface ExportResultSummary {
  resultId: string;
  output: string;
  bytes: number;
}

export function registerExportResultCommand(program: Command): void {
  const command = addCommonOptions(
    program
      .command('export-result <result-id>')
      .description('Export an existing complete snapshot to a local CSV file'),
  );
  command.requiredOption('--output <file>', 'Local CSV file path');
  command.addHelpText(
    'after',
    [
      '',
      'Use the same --session-id or DATAAGENT_SESSION_ID as the preview_data call.',
      'Only untruncated result IDs accessible to the current user can be exported.',
      'Analyze the exported CSV with a local Python script instead of printing full data.',
    ].join('\n'),
  );
  command.action(async (resultId: string) => {
    const options = command.opts<ExportResultOptions>();
    const runtimeOptions: CommonOptions = {
      ...options,
      timeout: options.timeout ?? '300',
    };
    const runtime = await createRuntime(runtimeOptions);
    const abort = new AbortController();
    const onSigint = () => abort.abort();
    process.once('SIGINT', onSigint);
    try {
      const summary = await saveResultCsv(runtime.client, resultId, options.output, abort.signal);
      if (isJsonMode(options.json)) {
        printJson(summary);
      } else {
        printText(
          `Exported result ${summary.resultId} to ${summary.output} (${summary.bytes} bytes)`,
        );
      }
    } finally {
      process.off('SIGINT', onSigint);
    }
  });
}

async function saveResultCsv(
  client: DataAgentClient,
  resultId: string,
  outputPath: string,
  signal: AbortSignal,
): Promise<ExportResultSummary> {
  const partPath = `${outputPath}.${process.pid}.part`;
  let output: WriteStream | undefined;
  try {
    await client.exportResult(
      resultId,
      async response => {
        if (!response.body) {
          throw invalidExport('Export response has no body.');
        }
        output = createWriteStream(partPath);
        output.on('error', () => {});
        const reader = response.body.getReader();
        try {
          while (true) {
            const { done, value } = await reader.read();
            if (done) {
              break;
            }
            if (value && value.length > 0) {
              await writeChunk(output, value);
            }
          }
        } catch (error) {
          await reader.cancel().catch(() => {});
          throw error;
        }
        try {
          output.end();
          await finished(output);
        } catch (error) {
          throw outputFailure(error);
        }
      },
      signal,
    );
    const info = await stat(partPath);
    await rename(partPath, outputPath);
    return { resultId, output: outputPath, bytes: info.size };
  } catch (error) {
    output?.destroy();
    await rm(partPath, { force: true }).catch(() => {});
    if (error instanceof CliError) {
      throw error;
    }
    throw outputFailure(error);
  }
}

async function writeChunk(output: WriteStream, chunk: Uint8Array): Promise<void> {
  try {
    if (!output.write(Buffer.from(chunk))) {
      await once(output, 'drain');
    }
  } catch (error) {
    throw outputFailure(error);
  }
}

function invalidExport(message: string): CliError {
  return new CliError(ExitCode.Server, 'INVALID_RESPONSE', message);
}

function outputFailure(error: unknown): CliError {
  if (error instanceof CliError) {
    return error;
  }
  const message = error instanceof Error ? error.message : String(error);
  return new CliError(
    ExitCode.Usage,
    'OUTPUT_WRITE_FAILED',
    `Failed to write output file: ${message}`,
  );
}
