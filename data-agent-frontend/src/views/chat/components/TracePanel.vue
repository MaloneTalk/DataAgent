<!--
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
 -->

<script setup lang="ts">
  import { computed, ref } from 'vue';
  import type { ChatMessage, TraceStep } from '@/composables/useAgentChat';
  import { INTERACTIVE_TOOLS, isInteractiveTool } from '@/utils/interactiveTools';

  const props = defineProps<{
    message: ChatMessage;
  }>();

  const emit = defineEmits<{
    (e: 'previewReport', content: string): void;
  }>();

  const isExpanded = ref(false);
  const completionLabel = computed(() => {
    if (props.message.isStreaming) return '执行中';
    const error = props.message.traceSteps[props.message.traceSteps.length - 1];
    if (error?.type !== 'error') return '已完成';
    const labels: Record<string, string> = {
      REQUEST_CANCELLED: '已取消',
      QUERY_TIMEOUT: '查询超时',
      REQUEST_TIMEOUT: '请求超时',
      FORBIDDEN: '权限不足',
      TABLE_HIDDEN: '权限不足',
      SQL_SYNTAX_UNSUPPORTED: '语法不支持',
      SCHEMA_UPGRADE_REQUIRED: '数据库需升级',
      MODEL_EXECUTION_FAILED: '模型失败',
      MODEL_AUTHENTICATION_FAILED: '模型鉴权失败',
      MODEL_PROVIDER_UNAVAILABLE: '模型不可用',
      SQL_TERMINATION_UNCONFIRMED: '数据库任务终止未确认',
      STREAM_INTERRUPTED: '响应中断',
    };
    return labels[error.errorCode ?? ''] ?? '执行失败';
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
      parts.push(`${toolStepCount} 次工具调用`);
    }
    if (thinkCount > 0) {
      parts.push(`${thinkCount} 条思考`);
    }
    return parts.join(' | ') || `${props.message.traceSteps.length} 个步骤`;
  });

  const stepLabels: Record<string, string> = {
    thinking: '思考',
    tool_call: '动作',
    tool_result: '观察',
    question: '问题',
    report: '报告',
    error: '错误',
  };

  function stepLabel(step: TraceStep): string {
    if (step.type === 'tool_call' && isInteractiveTool(step.toolCall?.name)) {
      return `[${INTERACTIVE_TOOLS[step.toolCall!.name].label}]`;
    }
    if (step.type === 'tool_result' && isInteractiveTool(step.toolResult?.name)) {
      return `[${INTERACTIVE_TOOLS[step.toolResult!.name].resultLabel}]`;
    }
    return `[${stepLabels[step.type] ?? step.type}]`;
  }

  function stepContent(step: TraceStep): string {
    if (step.type === 'tool_call' && step.toolCall) {
      if (isInteractiveTool(step.toolCall.name)) {
        const def = INTERACTIVE_TOOLS[step.toolCall.name];
        return (step.toolCall.input[def.questionField] as string) ?? '等待用户输入...';
      }
      return `调用工具: ${step.toolCall.name}`;
    }
    if (step.type === 'tool_result' && step.toolResult) {
      if (isInteractiveTool(step.toolResult.name)) {
        return step.toolResult.output || '(无内容)';
      }
      return `工具 ${step.toolResult.name} 返回结果`;
    }
    if (step.type === 'question') {
      return `等待用户回答: ${step.content ?? ''}`;
    }
    if (step.type === 'report') {
      return '报告已生成';
    }
    if (step.type === 'error') {
      const message = step.content ?? '请求失败';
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
            预览报告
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
