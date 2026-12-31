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

import type {
  ChatStreamEvent,
  ChatStreamEventType,
  ToolResultInfo,
  ChartPayload,
} from '@/api/agent';
import { translate } from '@/i18n';

export interface MessageDisplay {
  text: string;
  summary: string;
  charts: { id: string; chart: ChartPayload }[];
  downloads: DownloadFile[];
}

export interface TraceStep {
  type: ChatStreamEventType;
  content: string | null;
  toolCall: { id: string; name: string; input: Record<string, unknown> } | null;
  toolResult: ToolResultInfo | null;
  errorCode: string | null;
}

export interface ChatMessage {
  id: string;
  role: 'user' | 'agent';
  content: string;
  traceSteps: TraceStep[];
  isStreaming: boolean;
  timestamp: number;
  summaryStarted?: boolean;
  display: MessageDisplay;
}

const DOWNLOAD_RE =
  /\/api\/(table-exports|results)\/([0-9a-f-]{36})\/download(?:\?([^\s<>"')\]]*))?/gi;
export type DownloadFile = { id: string; result: boolean; format?: string };

function extractDownloads(text: string, traceSteps: TraceStep[]) {
  const files: DownloadFile[] = [];
  const lines = text.split('\n').filter(line => {
    const matches = [...line.matchAll(DOWNLOAD_RE)].filter(
      match =>
        match[1].toLowerCase() === 'table-exports' ||
        traceSteps.some(step => step.toolResult?.downloadUrl === match[0]),
    );
    if (matches.length === 0) {
      return true;
    }
    files.push(
      ...matches.map(match => {
        const format = new URLSearchParams(match[3]).get('format')?.toLowerCase();
        // 会话只能由当前页面提供；消息 URL 中的 sessionId 不参与下载请求。
        return {
          id: match[2],
          result: match[1].toLowerCase() === 'results',
          format: format && ['csv', 'xlsx', 'json'].includes(format) ? format : undefined,
        };
      }),
    );
    return false;
  });
  return { text: lines.join('\n').trim(), files };
}

export function prepareMessage(message: Omit<ChatMessage, 'display'>): ChatMessage {
  const marker = /\n\nSummary[:：]\n/.exec(message.content);
  const text = marker ? message.content.slice(0, marker.index) : message.content;
  const summary = marker ? message.content.slice(marker.index + marker[0].length) : '';
  const charts = new Map<string, ChartPayload>();
  const files = new Map<string, DownloadFile>();
  const downloadUrls: string[] = [];
  for (const step of message.traceSteps) {
    const result = step.toolResult;
    if (result?.name === 'generate_chart' && result.chart) charts.set(result.id, result.chart);
    downloadUrls.push(
      result?.downloadUrl ??
        (result?.name === 'export_table'
          ? result.output.split('\n').find(line => line.startsWith('Download URL: ')) || ''
          : ''),
    );
  }
  for (const source of [text, ...downloadUrls]) {
    for (const file of extractDownloads(source, message.traceSteps).files) {
      files.set(`${file.result}:${file.id}:${file.format || ''}`, file);
    }
  }
  return {
    ...message,
    display: {
      text: extractDownloads(text, message.traceSteps).text,
      summary,
      charts: [...charts].map(([id, chart]) => ({ id, chart })),
      downloads: [...files.values()],
    },
  };
}

export function reduceChatEvent(message: ChatMessage, event: ChatStreamEvent): ChatMessage {
  let content = message.content;
  let summaryStarted = message.summaryStarted ?? false;
  const traceSteps = [...message.traceSteps];
  const step: TraceStep = { ...event, errorCode: event.errorCode ?? null };
  if (event.type === 'text' && event.content) content += event.content;
  if (event.type === 'summary' && event.content) {
    content += (summaryStarted ? '' : '\n\nSummary:\n') + event.content;
    summaryStarted = true;
  }
  if (event.type === 'error') {
    content += `\n\n${translate('chat.requestFailed')}: ${event.content ?? translate('chat.retryHint')}`;
    traceSteps.push(step);
  }
  if (event.type === 'thinking') {
    const last = traceSteps[traceSteps.length - 1];
    if (last?.type === 'thinking') {
      traceSteps[traceSteps.length - 1] = {
        ...last,
        content: (last.content ?? '') + (event.content ?? ''),
      };
    } else traceSteps.push(step);
  }
  if (event.type === 'tool_call' || event.type === 'tool_result' || event.type === 'report') {
    traceSteps.push(step);
  }
  return prepareMessage({ ...message, content, traceSteps, summaryStarted });
}
