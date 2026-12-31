<!--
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
 -->

<script setup lang="ts">
  import { computed, ref } from 'vue';
  import { useI18n } from 'vue-i18n';
  import type { ChatMessage, TraceStep } from '@/composables/useAgentChat';
  import { INTERACTIVE_TOOLS, isInteractiveTool } from '@/utils/interactiveTools';

  const { t } = useI18n();
  const props = defineProps<{
    message: ChatMessage;
  }>();

  const emit = defineEmits<{
    (e: 'previewReport', content: string): void;
  }>();

  const isExpanded = ref(false);
  const COMPLETION_CODES = {
    REQUEST_CANCELLED: true,
    QUERY_TIMEOUT: true,
    REQUEST_TIMEOUT: true,
    FORBIDDEN: true,
    TABLE_HIDDEN: true,
    SQL_SYNTAX_UNSUPPORTED: true,
    SCHEMA_UPGRADE_REQUIRED: true,
    MODEL_EXECUTION_FAILED: true,
    MODEL_AUTHENTICATION_FAILED: true,
    MODEL_PROVIDER_UNAVAILABLE: true,
    SQL_TERMINATION_UNCONFIRMED: true,
    STREAM_INTERRUPTED: true,
  };
  const completionLabel = computed(() => {
    if (props.message.isStreaming) return t('chat.completion.running');
    const error = props.message.traceSteps[props.message.traceSteps.length - 1];
    if (error?.type !== 'error') return t('chat.completion.done');
    const code = error.errorCode ?? '';
    if (code) {
      const key = `chat.completion.${code}`;
      if (code in COMPLETION_CODES) return t(key);
    }
    return t('chat.completion.failed');
  });

  function toggleExpand() {
    isExpanded.value = !isExpanded.value;
  }

  const summaryLabel = computed(() => {
    let toolStepCount = 0;
    let thinkCount = 0;
    for (const step of props.message.traceSteps) {
      if (step.type === 'tool_call' || step.type === 'tool_result') {
        toolStepCount += 1;
      } else if (step.type === 'thinking') {
        thinkCount += 1;
      }
    }

    const parts: string[] = [];
    if (toolStepCount > 0) {
      parts.push(t('chat.traceSummary.toolCalls', { count: toolStepCount }));
    }
    if (thinkCount > 0) {
      parts.push(t('chat.traceSummary.thoughts', { count: thinkCount }));
    }
    return (
      parts.join(' | ') || t('chat.traceSummary.steps', { count: props.message.traceSteps.length })
    );
  });

  function stepLabel(step: TraceStep): string {
    if (step.type === 'tool_call' && isInteractiveTool(step.toolCall?.name)) {
      return `[${t(INTERACTIVE_TOOLS[step.toolCall!.name].labelKey)}]`;
    }
    if (step.type === 'tool_result' && isInteractiveTool(step.toolResult?.name)) {
      return `[${t(INTERACTIVE_TOOLS[step.toolResult!.name].resultLabelKey)}]`;
    }
    return `[${t(`chat.steps.${step.type}`)}]`;
  }

  function stepContent(step: TraceStep): string {
    if (step.type === 'tool_call' && step.toolCall) {
      if (isInteractiveTool(step.toolCall.name)) {
        const def = INTERACTIVE_TOOLS[step.toolCall.name];
        return (step.toolCall.input[def.questionField] as string) ?? t('chat.waitingUserInput');
      }
      return t('chat.toolCall', { name: step.toolCall.name });
    }
    if (step.type === 'tool_result' && step.toolResult) {
      if (isInteractiveTool(step.toolResult.name)) {
        return step.toolResult.output || t('chat.noContent');
      }
      return t('chat.toolResult', { name: step.toolResult.name });
    }
    if (step.type === 'question') {
      return t('chat.questionWaiting', { content: step.content ?? '' });
    }
    if (step.type === 'report') {
      return t('chat.reportGenerated');
    }
    if (step.type === 'error') {
      const message = step.content ?? t('chat.requestFailed');
      return step.errorCode ? `[${step.errorCode}] ${message}` : message;
    }
    return step.content ?? '';
  }

  function formatJson(obj: unknown): string {
    try {
      return JSON.stringify(obj, null, 2);
    } catch {
      return String(obj);
    }
  }

  function displayMultiline(text: string | null): string {
    if (!text) return '';
    return text.replace(/\\n/g, '\n');
  }
</script>

<template>
  <div v-if="message.traceSteps.length > 0" class="trace-panel" :class="{ expanded: isExpanded }">
    <div class="trace-panel__header" @click="toggleExpand">
      <span class="trace-panel__arrow">></span>
      <span class="trace-panel__dot"></span>
      <span v-if="message.isStreaming" class="trace-panel__spinner"></span>
      <span class="trace-panel__title">{{ completionLabel }}</span>
      <span class="trace-panel__summary">{{ summaryLabel }}</span>
    </div>
    <div v-show="isExpanded" class="trace-panel__body">
      <div
        v-for="(step, idx) in message.traceSteps"
        :key="idx"
        class="trace-step"
        :class="`trace-step--${step.type}`"
      >
        <span class="trace-step__label">{{ stepLabel(step) }}</span>
        <span class="trace-step__content">{{ displayMultiline(stepContent(step)) }}</span>
        <div v-if="step.type === 'tool_call' && step.toolCall" class="trace-step__code">
          <div class="code-label">Input:</div>
          <pre class="code-block">{{ displayMultiline(formatJson(step.toolCall.input)) }}</pre>
        </div>
        <div
          v-if="
            step.type === 'tool_result' &&
            step.toolResult &&
            !isInteractiveTool(step.toolResult.name)
          "
          class="trace-step__code"
        >
          <div class="code-label">Output:</div>
          <pre class="code-block">{{ displayMultiline(step.toolResult.output) }}</pre>
        </div>
        <div v-if="step.type === 'report' && step.toolResult" class="trace-step__code">
          <el-button link type="primary" @click="emit('previewReport', step.toolResult!.output)">
            {{ t('chat.previewReport') }}
          </el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
  .trace-panel {
    background: var(--app-bg-page);
    border: 1px solid var(--app-border);
    border-radius: 8px;
    margin-bottom: 16px;
    overflow: hidden;
    transition:
      background-color 0.2s,
      border-color 0.2s;
  }

  .trace-panel__header {
    padding: 10px 16px;
    cursor: pointer;
    font-size: 13px;
    font-weight: 500;
    color: var(--app-text-secondary);
    display: flex;
    align-items: center;
    gap: 8px;
    user-select: none;
  }

  .trace-panel__header:hover {
    background: var(--app-bg-hover);
  }

  .trace-panel__arrow {
    font-size: 10px;
    color: var(--app-text-muted);
    transition: transform 0.2s;
  }

  .trace-panel.expanded .trace-panel__arrow {
    transform: rotate(90deg);
  }

  .trace-panel__dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: #16a34a;
  }

  .trace-panel__title {
    white-space: nowrap;
  }

  .trace-panel__spinner {
    width: 10px;
    height: 10px;
    border: 2px solid var(--app-border);
    border-top-color: var(--app-accent);
    border-radius: 50%;
    animation: spin 0.8s linear infinite;
  }

  .trace-panel__summary {
    color: var(--app-text-muted);
    font-weight: normal;
    margin-left: auto;
  }

  .trace-panel__body {
    padding: 0 16px 16px 16px;
    border-top: 1px solid var(--app-border);
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
    font-size: 12px;
  }

  .trace-step {
    margin-top: 12px;
    padding-left: 12px;
    border-left: 2px solid var(--app-border);
    position: relative;
    line-height: 1.6;
  }

  .trace-step::before {
    content: '';
    position: absolute;
    left: -5px;
    top: 6px;
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: var(--app-text-muted);
  }

  .trace-step__label {
    font-weight: 600;
    margin-right: 6px;
  }

  .trace-step__content {
    color: var(--app-text-secondary);
    white-space: pre-wrap;
  }

  .trace-step--thinking,
  .trace-step--thinking .trace-step__label {
    color: var(--app-text-muted);
  }

  .trace-step--tool_call,
  .trace-step--tool_call .trace-step__label {
    color: var(--app-link);
  }

  .trace-step--tool_result,
  .trace-step--tool_result .trace-step__label {
    color: #16a34a;
  }

  .trace-step--question,
  .trace-step--question .trace-step__label {
    color: #d97706;
  }

  .trace-step--summary,
  .trace-step--summary .trace-step__label {
    color: #7c3aed;
  }

  .trace-step--report,
  .trace-step--report .trace-step__label {
    color: #2563eb;
  }

  .trace-step--error,
  .trace-step--error .trace-step__label {
    color: #dc2626;
  }

  .trace-step__code {
    margin-top: 8px;
  }

  .code-label {
    color: var(--app-text-muted);
    font-size: 11px;
    margin-bottom: 4px;
  }

  .code-block {
    background: #1e293b;
    color: #e2e8f0;
    padding: 10px;
    border-radius: 6px;
    overflow-x: auto;
    white-space: pre-wrap;
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
    font-size: 12px;
    line-height: 1.5;
    margin: 0;
  }

  @keyframes spin {
    to {
      transform: rotate(360deg);
    }
  }
</style>
