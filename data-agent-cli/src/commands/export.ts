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

import { createWriteStream, type WriteStream } from 'node:fs';
import { rename, rm, stat } from 'node:fs/promises';
import { once } from 'node:events';
import { finished } from 'node:stream/promises';
import type { Command } from 'commander';
import type { DataAgentClient } from '../client/DataAgentClient.js';
import { CliError, ExitCode } from '../errors.js';
import { readInput } from '../input.js';
import type { CommonOptions } from '../options.js';
import { isJsonMode, printJson, printText } from '../output.js';
import { addCommonOptions, createRuntime } from './common.js';

interface ExportOptions extends CommonOptions {
  input: string;
  output: string;
}

interface ExportSummary {
  output: string;
  rowCount: number;
  bytes: number;
}

export function registerExportCommand(program: Command): void {
  const command = addCommonOptions(
    program
      .command('export')
      .description('Stream full SQL query results to a local CSV file for local analysis'),
  );
  command.addHelpText(
    'after',
    [
      '',
      'Use preview_data for a 100-row preview; use export to stream complete SELECT rows within server limits.',
      'Write and run a local Python script against the exported CSV for analysis instead of printing full data.',
    ].join('\n'),
  );
  command.requiredOption(
    '--input <json>',
    'JSON object with datasource_id and sql, @file, or - for stdin',
  );
  command.requiredOption('--output <file>', 'Local CSV file path');
  command.action(async () => {
    const options = command.opts<ExportOptions>();
    const input = await readInput(options.input);
    const runtimeOptions: CommonOptions = {
      ...options,
      timeout: options.timeout ?? '300',
    };
    const runtime = await createRuntime(runtimeOptions);
    const abort = new AbortController();
    const onSigint = () => abort.abort();
    process.once('SIGINT', onSigint);
    try {
      const summary = await exportToCsv(runtime.client, input, options.output, abort.signal);
      if (isJsonMode(options.json)) {
        printJson(summary);
      } else {
        printText(
          `Exported ${summary.rowCount} rows to ${summary.output} (${summary.bytes} bytes)`,
        );
      }
    } finally {
      process.off('SIGINT', onSigint);
    }
  });
}

async function exportToCsv(
  client: DataAgentClient,
  input: Record<string, unknown>,
  outputPath: string,
  signal: AbortSignal,
): Promise<ExportSummary> {
  const partPath = `${outputPath}.${process.pid}.part`;
  let output: WriteStream | undefined;
  let columns: string[] | null = null;
  let rowCount = 0;
  let ended = false;

  const write = async (text: string): Promise<void> => {
    if (!output) {
      throw new CliError(ExitCode.Server, 'INVALID_RESPONSE', 'Export output is not ready.');
    }
    try {
      if (!output.write(text)) {
        await once(output, 'drain');
      }
    } catch (error) {
      throw outputFailure(error);
    }
  };

  const handleFrame = async (frame: unknown): Promise<void> => {
    if (!isRecord(frame) || typeof frame.type !== 'string') {
      throw invalidExport('Export frame must be a JSON object with a type.');
    }
    if (frame.type === 'meta') {
      if (columns || !isStringArray(frame.columns)) {
        throw invalidExport('Export metadata frame is invalid or duplicated.');
      }
      columns = frame.columns;
      await write(`\ufeff${csvLine(columns)}\n`);
      return;
    }
    if (frame.type === 'rows') {
      if (!columns || !Array.isArray(frame.rows)) {
        throw invalidExport('Export rows frame is missing metadata or rows.');
      }
      for (const row of frame.rows) {
        if (!Array.isArray(row)) {
          throw invalidExport('Export row must be an array.');
        }
        await write(`${csvLine(columns.map((_, index) => row[index]))}\n`);
        rowCount += 1;
      }
      return;
    }
    if (frame.type === 'end') {
      if (frame.rowCount !== rowCount) {
        throw invalidExport('Export stream ended with an unexpected row count.');
      }
      ended = true;
      return;
    }
    if (frame.type === 'error') {
      const errorCode = typeof frame.errorCode === 'string' ? frame.errorCode : 'EXPORT_FAILED';
      const message = typeof frame.message === 'string' ? frame.message : 'Export failed.';
      throw new CliError(ExitCode.Server, errorCode, message);
    }
    throw invalidExport(`Unknown export frame type: ${frame.type}`);
  };

  try {
    await client.exportSql(
      input,
      async response => {
        if (!response.body) {
          throw invalidExport('Export response has no body.');
        }
        output = createWriteStream(partPath, { encoding: 'utf8' });
        output.on('error', () => {});
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = '';
        try {
          while (true) {
            const { done, value } = await reader.read();
            if (done) {
              break;
            }
            buffer += decoder.decode(value, { stream: true });
            let newline = buffer.indexOf('\n');
            while (newline >= 0) {
              const line = buffer.slice(0, newline).trim();
              buffer = buffer.slice(newline + 1);
              if (line) {
                await handleFrame(parseFrame(line));
              }
              newline = buffer.indexOf('\n');
            }
          }
          buffer += decoder.decode();
          if (buffer.trim()) {
            await handleFrame(parseFrame(buffer.trim()));
          }
        } catch (error) {
          await reader.cancel().catch(() => {});
          throw error;
        }
        if (!ended) {
          throw new CliError(
            ExitCode.Server,
            'INCOMPLETE_EXPORT',
            'Export stream ended before the completion frame.',
          );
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
    return { output: outputPath, rowCount, bytes: info.size };
  } catch (error) {
    output?.destroy();
    await rm(partPath, { force: true }).catch(() => {});
    throw outputFailure(error);
  }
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

function parseFrame(line: string): unknown {
  try {
    return JSON.parse(line) as unknown;
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error);
    throw invalidExport(`Invalid export frame JSON: ${message}`);
  }
}

function invalidExport(message: string): CliError {
  return new CliError(ExitCode.Server, 'INVALID_RESPONSE', message);
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isStringArray(value: unknown): value is string[] {
  return Array.isArray(value) && value.every(item => typeof item === 'string');
}

function csvLine(values: unknown[]): string {
  return values.map(csvCell).join(',');
}

function csvCell(value: unknown): string {
  const raw = csvText(value);
  const checkValue = raw.trimStart();
  let safe = raw;
  if (checkValue.length > 0 && ['=', '+', '-', '@'].includes(checkValue[0])) {
    safe = `'${raw}`;
  }
  if (/[",\n\r]/.test(safe)) {
    return `"${safe.replace(/"/g, '""')}"`;
  }
  return safe;
}

function csvText(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  if (typeof value === 'string') {
    return value;
  }
  if (typeof value === 'number' || typeof value === 'boolean') {
    return String(value);
  }
  return JSON.stringify(value);
}
