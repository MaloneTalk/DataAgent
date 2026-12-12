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
  import { ref, nextTick, watch, onMounted, computed } from 'vue';
  import { useRoute, useRouter } from 'vue-router';
  import { useAgentChat } from '@/composables/useAgentChat';
  import { useDatasource } from '@/composables/useDatasource';
  import { useUserStore } from '@/stores/user';
  import ChatMessage from '@/views/chat/components/ChatMessage.vue';
  import ChatInput from '@/views/chat/components/ChatInput.vue';
  import SessionList from '@/views/chat/components/SessionList.vue';
  import ReportPreviewDialog from '@/views/report/ReportPreviewDialog.vue';
  import ReportList from '@/views/report/ReportList.vue';
  import EvidenceList from '@/views/evidence/EvidenceList.vue';

  const route = useRoute();
  const router = useRouter();
  const userStore = useUserStore();
  const canChat = computed(() => userStore.hasPermission('analysis:chat:use'));
  const canReadSessions = computed(() => userStore.hasPermission('analysis:session:read'));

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

  const {
    list: datasources,
    loading: datasourcesLoading,
    error: datasourcesError,
    fetchList: fetchDatasources,
  } = useDatasource();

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
    if (canChat.value) void fetchDatasources();
    const sid = route.params.sessionId as string | undefined;
    if (sid) {
      await loadSession(sid);
    }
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
    if (!canChat.value) return;
    const sid = await ensureSession();
    if (sessionId.value !== sid) return;
    sendMessage(text);
    if (!activeSessionId.value) {
      router.replace(`/chat/${sid}`);
    }
  }

  function handleNewSession() {
    if (!canChat.value) return;
    newSession();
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
      <div class="chat-view__header">
        <div class="chat-view__header-left">
          <button v-if="canReadSessions" class="chat-view__toggle-btn" @click="toggleSessionList">
            {{ showSessionList ? '◁' : '▷' }}
          </button>
        </div>
        <div class="chat-view__header-right">
          <template v-if="canChat">
            <el-select
              v-model="selectedDatasourceIds"
              class="chat-view__datasource-select"
              aria-label="选择聊天数据源"
              placeholder="全部可访问数据源"
              no-data-text="暂无可访问的数据源"
              multiple
              filterable
              clearable
              collapse-tags
              collapse-tags-tooltip
              :multiple-limit="20"
              :loading="datasourcesLoading"
              :disabled="
                isStreaming || !!pendingQuestion || datasourcesLoading || !!datasourcesError
              "
            >
              <el-option
                v-for="ds in datasources"
                :key="ds.id"
                :value="ds.id"
                :label="ds.status === 'ACTIVE' ? ds.name : `${ds.name}（已停用）`"
                :disabled="ds.status !== 'ACTIVE'"
              />
            </el-select>
            <el-button
              v-if="datasourcesError"
              text
              type="primary"
              :loading="datasourcesLoading"
              @click="fetchDatasources"
            >
              数据源加载失败，重试
            </el-button>
          </template>
          <el-button v-permission="'asset:report:read'" text @click="reportDialogVisible = true">
            会话报告
          </el-button>
          <el-button
            v-permission="'asset:evidence:read'"
            text
            @click="evidenceDialogVisible = true"
          >
            数据证据
          </el-button>
          <el-button v-if="canChat" text @click="handleNewSession">新建会话</el-button>
        </div>
      </div>

      <div ref="messagesContainer" class="chat-view__messages">
        <div v-if="messages.length === 0" class="chat-view__empty">
          <div class="chat-view__empty-text">
            {{ canChat ? '开始对话，让 AI 帮你分析数据' : '选择会话查看历史记录' }}
          </div>
          <div v-if="canChat" class="chat-view__empty-hints">
            <div
              class="hint-item"
              @click="handleSend('帮我查一下上个月高价值用户都买了哪些品类的商品？')"
            >
              "帮我查一下上个月高价值用户都买了哪些品类的商品？"
            </div>
            <div class="hint-item" @click="handleSend('分析今年第一季度的销售趋势')">
              "分析今年第一季度的销售趋势"
            </div>
            <div class="hint-item" @click="handleSend('统计各地区的用户活跃情况')">
              "统计各地区的用户活跃情况"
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
          思考中...
        </div>
      </div>

      <ChatInput
        v-if="canChat"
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
        title="报告预览"
        :content="previewContent"
      />

      <el-dialog
        v-model="reportDialogVisible"
        title="会话报告"
        width="960px"
        top="30px"
        destroy-on-close
      >
        <ReportList :fixed-session-id="sessionId ?? undefined" embedded />
      </el-dialog>

      <el-dialog
        v-model="evidenceDialogVisible"
        title="数据证据"
        width="960px"
        top="30px"
        destroy-on-close
      >
        <EvidenceList :fixed-session-id="sessionId ?? undefined" />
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

  .chat-view__header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    gap: 8px;
    padding: 12px 20px;
    border-bottom: 1px solid var(--app-border);
    flex-shrink: 0;
  }

  .chat-view__header-left {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  .chat-view__header-right {
    flex: 1;
    display: flex;
    flex-wrap: wrap;
    justify-content: flex-end;
    align-items: center;
    min-width: 0;
    gap: 4px;
  }

  .chat-view__datasource-select {
    width: 240px;
    max-width: 100%;
  }

  .chat-view__toggle-btn {
    background: none;
    border: none;
    font-size: 14px;
    color: var(--app-text-muted);
    padding: 4px 8px;
    border-radius: 4px;
    cursor: pointer;
    transition:
      color 0.15s,
      background-color 0.15s;
  }

  .chat-view__toggle-btn:hover {
    color: var(--app-text-primary);
    background: var(--app-bg-hover);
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
