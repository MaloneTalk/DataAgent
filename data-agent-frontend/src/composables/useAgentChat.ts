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

import { ref, shallowRef } from 'vue';
import { streamChat, fetchSessionHistory, createSession, cancelChat } from '@/api/agent';
import { ApiError } from '@/api/request';
import { INTERACTIVE_TOOLS, isInteractiveTool } from '@/utils/interactiveTools';

export interface PendingQuestion {
  toolCallId: string;
  toolName: string;
  question: string;
  datasourceIds: number[];
}

export type { ChatMessage, TraceStep } from './chatReducer';
import { prepareMessage, reduceChatEvent, type ChatMessage } from './chatReducer';
import { translate } from '@/i18n';
import { useSecondFactorStore } from '@/stores/secondFactor';
import type { ChatRequest, SecondFactorResume } from '@/api/agent';

let seq = 0;
function nextId(): string {
  return `msg_${Date.now()}_${++seq}`;
}

export function useAgentChat(initialSessionId?: string) {
  const messages = shallowRef<ChatMessage[]>([]);
  const isStreaming = ref(false);
  const isStopping = ref(false);
  const sessionId = ref<string | null>(initialSessionId || null);
  let sessionCreation: Promise<string> | null = null;
  let sessionVersion = 0;
  const abortController = shallowRef<AbortController | null>(null);
  let activeExecutionId: string | null = null;
  const pendingQuestion = ref<PendingQuestion | null>(null);
  const secondFactorStore = useSecondFactorStore();
  const selectedDatasourceIds = ref<number[]>([]);
  const lastReportContent = ref<string | null>(null);

  function addUserMessage(text: string): ChatMessage {
    const msg = prepareMessage({
      id: nextId(),
      role: 'user',
      content: text,
      traceSteps: [],
      isStreaming: false,
      timestamp: Date.now(),
    });
    messages.value = [...messages.value, msg];
    return msg;
  }

  function addAgentMessage(): ChatMessage {
    const msg = prepareMessage({
      id: nextId(),
      role: 'agent',
      content: '',
      traceSteps: [],
      isStreaming: true,
      timestamp: Date.now(),
    });
    messages.value = [...messages.value, msg];
    return msg;
  }

  function updateAgentMessage(msgId: string, updater: (msg: ChatMessage) => void) {
    messages.value = messages.value.map(m => {
      if (m.id !== msgId) return m;
      const cloned = { ...m, traceSteps: [...m.traceSteps] };
      updater(cloned);
      return prepareMessage(cloned);
    });
  }

  async function loadHistory(sid: string) {
    newSession();
    sessionId.value = sid;
    const version = sessionVersion;

    const turns = await fetchSessionHistory(sid);
    if (version !== sessionVersion) return;
    messages.value = turns.map(turn =>
      prepareMessage({
        id: nextId(),
        role: (turn.role === 'USER' ? 'user' : 'agent') as 'user' | 'agent',
        content: turn.content,
        traceSteps: turn.traceSteps,
        isStreaming: false,
        timestamp: Date.now(),
      }),
    );
  }

  async function ensureSession(modelConfigId?: number): Promise<string> {
    if (sessionId.value) return sessionId.value;
    if (!sessionCreation) {
      if (modelConfigId == null) {
        throw new Error(translate('chat.selectModelFirst'));
      }
      const version = sessionVersion;
      const creation = createSession(modelConfigId)
        .then(sid => {
          if (version === sessionVersion) sessionId.value = sid;
          return sid;
        })
        .finally(() => {
          if (sessionCreation === creation) sessionCreation = null;
        });
      sessionCreation = creation;
    }
    return sessionCreation;
  }

  async function consumeChatStream(
    request: ChatRequest,
    agentMsgId: string,
    controller: AbortController,
    datasourceIds: number[],
  ): Promise<SecondFactorResume | null> {
    let pendingResume: SecondFactorResume | null = null;
    for await (const event of streamChat(request, controller.signal)) {
      if (controller.signal.aborted) break;
      if (isStopping.value) continue;
      if (event.errorCode === 'FORBIDDEN') window.dispatchEvent(new Event('permissions-changed'));
      messages.value = messages.value.map(message =>
        message.id === agentMsgId ? reduceChatEvent(message, event) : message,
      );
      if (event.type === 'tool_call' && isInteractiveTool(event.toolCall?.name)) {
        const call = event.toolCall!;
        const def = INTERACTIVE_TOOLS[call.name];
        pendingQuestion.value = {
          toolCallId: call.id,
          toolName: call.name,
          question: (call.input[def.questionField] as string) ?? '',
          datasourceIds: [...datasourceIds],
        };
      }
      if (event.type === 'second_factor_required' && event.toolCall) {
        pendingResume = {
          toolCallId: event.toolCall.id,
          toolName: event.toolCall.name,
        };
      }
      if (event.type === 'report') lastReportContent.value = event.toolResult?.output ?? null;
    }
    return pendingResume;
  }

  async function sendMessage(text: string, modelConfigId?: number) {
    if (isStreaming.value || !text.trim()) return;

    const pq = pendingQuestion.value;
    const datasourceIds = [...(pq?.datasourceIds ?? selectedDatasourceIds.value)];
    const version = sessionVersion;
    const currentSessionId = await ensureSession(modelConfigId);
    if (version !== sessionVersion || isStreaming.value) return;
    addUserMessage(text);
    const agentMsg = addAgentMessage();
    isStreaming.value = true;

    const controller = new AbortController();
    const executionId = crypto.getRandomValues(new Uint32Array(4)).join('-');
    abortController.value = controller;
    activeExecutionId = executionId;

    pendingQuestion.value = null;

    const request: ChatRequest =
      pq != null
        ? {
            sessionId: currentSessionId,
            executionId,
            datasourceIds,
            toolResults: [{ toolCallId: pq.toolCallId, toolName: pq.toolName, output: text }],
          }
        : {
            sessionId: currentSessionId,
            executionId,
            datasourceIds,
            message: text,
          };

    try {
      let pendingResume = await consumeChatStream(request, agentMsg.id, controller, datasourceIds);
      while (pendingResume && !isStopping.value && !controller.signal.aborted) {
        const verified = await secondFactorStore.promptStepUp();
        if (!verified || isStopping.value || controller.signal.aborted) break;
        activeExecutionId = crypto.getRandomValues(new Uint32Array(4)).join('-');
        pendingResume = await consumeChatStream(
          {
            sessionId: currentSessionId,
            executionId: activeExecutionId,
            datasourceIds,
            secondFactorResume: pendingResume,
          },
          agentMsg.id,
          controller,
          datasourceIds,
        );
      }
    } catch (e) {
      if ((e as Error).name !== 'AbortError') {
        updateAgentMessage(agentMsg.id, msg => {
          const errorCode =
            e instanceof ApiError ? (e.errorCode ?? 'REQUEST_FAILED') : 'REQUEST_FAILED';
          const content = (e as Error).message;
          msg.content += `\n\n${translate('chat.requestFailed')}: ${content}`;
          msg.traceSteps.push({
            type: 'error',
            content,
            errorCode,
            toolCall: null,
            toolResult: null,
          });
        });
      }
    } finally {
      if (!isStopping.value) {
        updateAgentMessage(agentMsg.id, msg => {
          msg.isStreaming = false;
        });
        if (abortController.value === controller) {
          isStreaming.value = false;
          abortController.value = null;
          activeExecutionId = null;
        }
      }
    }
  }

  async function stopStreaming() {
    const controller = abortController.value;
    const executionId = activeExecutionId;
    const sid = sessionId.value;
    const messageId = messages.value[messages.value.length - 1]?.id;
    if (!controller || !executionId || !sid || !messageId || isStopping.value) return;
    isStopping.value = true;
    let errorCode = 'REQUEST_CANCELLED';
    let content = translate('chat.cancelled');
    try {
      await cancelChat(sid, executionId);
    } catch (e) {
      errorCode =
        e instanceof ApiError
          ? (e.errorCode ?? 'SQL_TERMINATION_UNCONFIRMED')
          : 'SQL_TERMINATION_UNCONFIRMED';
      content = translate('chat.cancelUnconfirmed', { message: (e as Error).message });
    } finally {
      controller.abort();
      updateAgentMessage(messageId, msg => {
        msg.content += `\n\n${content}`;
        msg.traceSteps.push({
          type: 'error',
          content,
          errorCode,
          toolCall: null,
          toolResult: null,
        });
        msg.isStreaming = false;
      });
      if (abortController.value === controller) {
        isStreaming.value = false;
        isStopping.value = false;
        abortController.value = null;
        activeExecutionId = null;
        pendingQuestion.value = null;
      }
    }
  }

  function newSession() {
    void stopStreaming();
    sessionVersion++;
    sessionCreation = null;
    abortController.value?.abort();
    abortController.value = null;
    activeExecutionId = null;
    isStreaming.value = false;
    isStopping.value = false;
    messages.value = [];
    sessionId.value = null;
    pendingQuestion.value = null;
    selectedDatasourceIds.value = [];
    lastReportContent.value = null;
  }

  return {
    messages,
    isStreaming,
    isStopping,
    sessionId,
    pendingQuestion,
    selectedDatasourceIds,
    lastReportContent,
    loadHistory,
    ensureSession,
    sendMessage,
    stopStreaming,
    newSession,
  };
}
