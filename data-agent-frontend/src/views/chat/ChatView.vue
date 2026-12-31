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
  import { ref, nextTick, watch, onMounted, computed } from 'vue';
  import { useRoute, useRouter } from 'vue-router';
  import { ElMessage } from 'element-plus';
  import { useI18n } from 'vue-i18n';
  import { fetchAvailableModels, type AvailableModel } from '@/api/model';
  import { useAgentChat } from '@/composables/useAgentChat';
  import { useUserStore } from '@/stores/user';
  import ChatHeader from '@/views/chat/components/ChatHeader.vue';
  import ChatMessage from '@/views/chat/components/ChatMessage.vue';
  import ChatInput from '@/views/chat/components/ChatInput.vue';
  import SessionList from '@/views/chat/components/SessionList.vue';
  import ReportPreviewDialog from '@/views/report/ReportPreviewDialog.vue';
  import ReportList from '@/views/report/ReportList.vue';
  import EvidenceList from '@/views/evidence/EvidenceList.vue';

  const { t } = useI18n();
  const route = useRoute();
  const router = useRouter();
  const userStore = useUserStore();
  const canChat = computed(() => userStore.hasPermission('analysis:chat:use'));
  const canReadSessions = computed(() => userStore.hasPermission('analysis:session:read'));

  const availableModels = ref<AvailableModel[]>([]);
  const modelsLoading = ref(false);
  const modelsError = ref(false);
  const selectedModelConfigId = ref<number | null>(null);
  const modelUnavailable = computed(
    () =>
      canChat.value &&
      !modelsLoading.value &&
      (modelsError.value || availableModels.value.length === 0),
  );

  const {
    messages,
    isStreaming,
    isStopping,
    sessionId,
    pendingQuestion,
    selectedDatasourceIds,
    lastReportContent,
    sendMessage,
    stopStreaming,
    newSession,
    loadHistory,
    ensureSession,
  } = useAgentChat();

  const messagesContainer = ref<{ scrollTop: number; scrollHeight: number }>();
  const sessionListRef = ref<InstanceType<typeof SessionList>>();
  const showSessionList = ref(!canChat.value);
  const reportDialogVisible = ref(false);
  const evidenceDialogVisible = ref(false);
  const previewVisible = ref(false);
  const previewContent = ref('');

  // 用户在当前会话中发过的消息文本（用于输入框上下键历史导航）
  const userMessages = computed(() =>
    messages.value.filter(m => m.role === 'user').map(m => m.content),
  );

  async function loadModels() {
    if (!canChat.value) return;
    modelsLoading.value = true;
    modelsError.value = false;
    try {
      availableModels.value = await fetchAvailableModels();
      const exists = availableModels.value.some(m => m.id === selectedModelConfigId.value);
      if (!exists) {
        selectedModelConfigId.value = availableModels.value[0]?.id ?? null;
      }
    } catch {
      modelsError.value = true;
    } finally {
      modelsLoading.value = false;
    }
  }

  async function loadSession(sid: string) {
    if (canReadSessions.value) {
      await loadHistory(sid);
    } else {
      newSession();
      sessionId.value = sid;
    }
  }

  function showReportPreview(content: string) {
    previewContent.value = content;
    previewVisible.value = true;
  }

  watch(lastReportContent, content => {
    if (content) {
      showReportPreview(content);
    }
  });

  function toggleSessionList() {
    showSessionList.value = !showSessionList.value;
  }

  const activeSessionId = computed(() => {
    const sid = route.params.sessionId;
    return typeof sid === 'string' ? sid : null;
  });

  async function scrollToBottom() {
    await nextTick();
    if (messagesContainer.value) {
      messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight;
    }
  }

  watch(messages, () => scrollToBottom(), { deep: true });

  onMounted(async () => {
    await Promise.all([
      loadModels(),
      (async () => {
        const sid = route.params.sessionId as string | undefined;
        if (sid) {
          await loadSession(sid);
        }
      })(),
    ]);
  });

  watch(
    () => route.params.sessionId,
    async newSid => {
      // Avoid triggering loadHistory when router.replace updates URL on first message
      if (typeof newSid !== 'string') {
        newSession();
      } else if (newSid !== sessionId.value) {
        await loadSession(newSid);
      }
    },
  );

  watch(isStreaming, (val, prev) => {
    if (prev && !val) {
      sessionListRef.value?.loadList();
    }
  });

  async function handleSend(text: string) {
    if (!canChat.value || modelsLoading.value || modelUnavailable.value) return;
    if (!sessionId.value && selectedModelConfigId.value == null) {
      ElMessage.warning(t('chat.selectModelFirst'));
      return;
    }
    try {
      const sid = await ensureSession(selectedModelConfigId.value ?? undefined);
      if (sessionId.value !== sid) return;
      sendMessage(text, selectedModelConfigId.value ?? undefined);
      if (!activeSessionId.value) {
        router.replace(`/chat/${sid}`);
      }
    } catch {
      // 创建会话失败时错误已由统一请求拦截器提示。
    }
  }

  function handleNewSession() {
    if (!canChat.value) return;
    newSession();
    selectedModelConfigId.value = availableModels.value[0]?.id ?? null;
    router.push('/chat');
  }
</script>

<template>
  <div class="chat-view">
    <div
      v-if="canReadSessions"
      class="chat-view__session-panel"
      :class="{ 'chat-view__session-panel--hidden': !showSessionList }"
    >
      <SessionList
        ref="sessionListRef"
        :active-session-id="activeSessionId"
        @new-session="handleNewSession"
        @session-deleted="sessionListRef?.loadList()"
      />
    </div>

    <div class="chat-view__main">
      <ChatHeader
        v-model="selectedDatasourceIds"
        v-model:model-config-id="selectedModelConfigId"
        :available-models="availableModels"
        :models-loading="modelsLoading"
        :model-selection-locked="!!sessionId"
        :can-chat="canChat"
        :can-read-sessions="canReadSessions"
        :show-session-list="showSessionList"
        :is-streaming="isStreaming"
        :has-pending-question="!!pendingQuestion"
        @toggle-sessions="toggleSessionList"
        @show-reports="reportDialogVisible = true"
        @show-evidence="evidenceDialogVisible = true"
        @new-session="handleNewSession"
      />

      <div ref="messagesContainer" class="chat-view__messages">
        <el-alert
          v-if="canChat && modelsError"
          class="chat-view__model-alert"
          type="error"
          :closable="false"
          show-icon
          :title="t('chat.view.modelLoadFailed')"
        >
          <el-button type="primary" link :loading="modelsLoading" @click="loadModels">
            {{ t('chat.view.clickRetry') }}
          </el-button>
        </el-alert>
        <el-alert
          v-else-if="canChat && !modelsLoading && availableModels.length === 0"
          class="chat-view__model-alert"
          type="warning"
          :closable="false"
          show-icon
          :title="t('chat.view.noModel')"
          :description="t('chat.view.noModelDescription')"
        />
        <div v-if="messages.length === 0" class="chat-view__empty">
          <div class="chat-view__empty-text">
            {{
              canChat
                ? modelUnavailable
                  ? t('chat.view.configureModelHint')
                  : t('chat.view.startChatHint')
                : t('chat.view.selectSessionHint')
            }}
          </div>
          <div v-if="canChat && !modelUnavailable" class="chat-view__empty-hints">
            <div class="hint-item" @click="handleSend(t('chat.view.hint1'))">
              "{{ t('chat.view.hint1') }}"
            </div>
            <div class="hint-item" @click="handleSend(t('chat.view.hint2'))">
              "{{ t('chat.view.hint2') }}"
            </div>
            <div class="hint-item" @click="handleSend(t('chat.view.hint3'))">
              "{{ t('chat.view.hint3') }}"
            </div>
          </div>
        </div>

        <ChatMessage
          v-for="msg in messages"
          :key="msg.id"
          :message="msg"
          :session-id="sessionId"
          @preview-report="showReportPreview"
        />

        <div v-if="isStreaming && messages.length === 0" class="chat-view__thinking-hint">
          {{ t('chat.view.thinking') }}
        </div>
      </div>

      <ChatInput
        v-if="canChat && !modelUnavailable"
        :key="sessionId ?? 'new'"
        :is-streaming="isStreaming"
        :is-stopping="isStopping"
        :pending-question="pendingQuestion"
        :user-messages="userMessages"
        @send="handleSend"
        @stop="stopStreaming"
      />

      <ReportPreviewDialog
        v-model:visible="previewVisible"
        :title="t('chat.view.reportPreviewTitle')"
        :content="previewContent"
      />

      <el-dialog
        v-model="reportDialogVisible"
        :title="t('chat.view.sessionReportsTitle')"
        width="960px"
        top="30px"
        destroy-on-close
      >
        <ReportList :fixed-session-id="sessionId ?? undefined" embedded />
      </el-dialog>

      <el-dialog
        v-model="evidenceDialogVisible"
        :title="t('chat.view.evidenceTitle')"
        width="min(960px, 95vw)"
        top="30px"
        destroy-on-close
      >
        <EvidenceList :key="sessionId ?? 'new'" :fixed-session-id="sessionId ?? undefined" />
      </el-dialog>
    </div>
  </div>
</template>

<style scoped>
  .chat-view {
    display: flex;
    height: 100%;
    max-width: 1100px;
    margin: 0 auto;
  }

  .chat-view__session-panel {
    width: 260px;
    flex-shrink: 0;
    overflow: hidden;
    transition:
      width 0.2s,
      opacity 0.2s;
    opacity: 1;
  }

  .chat-view__session-panel--hidden {
    width: 0;
    opacity: 0;
  }

  .chat-view__main {
    flex: 1;
    display: flex;
    flex-direction: column;
    min-width: 0;
    background: var(--app-bg-card);
    border-radius: 8px;
    border: 1px solid var(--app-border);
    overflow: hidden;
    transition:
      background-color 0.2s,
      border-color 0.2s;
  }

  .chat-view__messages {
    flex: 1;
    overflow-y: auto;
    padding: 20px;
  }

  .chat-view__empty {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    padding: 60px 20px;
    color: var(--app-text-muted);
  }

  .chat-view__model-alert {
    margin: 12px 20px 0;
  }

  .chat-view__empty-text {
    font-size: 16px;
    margin-bottom: 24px;
    color: var(--app-text-secondary);
  }

  .chat-view__empty-hints {
    display: flex;
    flex-direction: column;
    gap: 8px;
    width: 100%;
    max-width: 480px;
  }

  .hint-item {
    padding: 10px 16px;
    background: var(--app-bg-page);
    border: 1px solid var(--app-border);
    border-radius: 8px;
    font-size: 13px;
    color: var(--app-text-secondary);
    cursor: pointer;
    transition: all 0.15s;
  }

  .hint-item:hover {
    border-color: var(--app-accent);
    color: var(--app-accent);
  }

  .chat-view__thinking-hint {
    color: var(--app-text-muted);
    font-style: italic;
  }
</style>
