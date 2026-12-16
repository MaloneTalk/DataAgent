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
  import { onMounted } from 'vue';
  import { useDatasource } from '@/composables/useDatasource';
  import type { AvailableModel } from '@/api/model';

  const props = defineProps<{
    availableModels: AvailableModel[];
    modelsLoading: boolean;
    modelSelectionLocked: boolean;
    canChat: boolean;
    canReadSessions: boolean;
    showSessionList: boolean;
    isStreaming: boolean;
    hasPendingQuestion: boolean;
  }>();

  const selectedDatasourceIds = defineModel<number[]>({ required: true });
  const modelConfigId = defineModel<number | null>('modelConfigId', { required: true });
  const emit = defineEmits<{
    'toggle-sessions': [];
    'show-reports': [];
    'show-evidence': [];
    'new-session': [];
  }>();

  const {
    list: datasources,
    loading: datasourcesLoading,
    error: datasourcesError,
    fetchList: fetchDatasources,
  } = useDatasource();

  onMounted(() => {
    if (props.canChat) void fetchDatasources();
  });
</script>

<template>
  <div class="chat-header">
    <div class="chat-header__left">
      <button
        v-if="canReadSessions"
        class="chat-header__toggle-btn"
        @click="emit('toggle-sessions')"
      >
        {{ showSessionList ? '◁' : '▷' }}
      </button>
    </div>
    <div class="chat-header__right">
      <template v-if="canChat">
        <el-select
          v-if="!modelSelectionLocked"
          v-model="modelConfigId"
          class="chat-header__model-select"
          aria-label="选择会话模型"
          placeholder="选择模型"
          no-data-text="暂无可用模型"
          :loading="modelsLoading"
          :disabled="
            isStreaming || hasPendingQuestion || modelsLoading || availableModels.length === 0
          "
        >
          <el-option
            v-for="model in availableModels"
            :key="model.id"
            :value="model.id"
            :label="`${model.name}（${model.provider} / ${model.modelName}）`"
          />
        </el-select>
        <el-tag v-else type="info" class="chat-header__model-locked">模型已锁定</el-tag>
        <el-select
          v-model="selectedDatasourceIds"
          class="chat-header__datasource-select"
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
          :disabled="isStreaming || hasPendingQuestion || datasourcesLoading || !!datasourcesError"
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
      <el-button v-permission="'asset:report:read'" text @click="emit('show-reports')">
        会话报告
      </el-button>
      <el-button v-permission="'asset:evidence:read'" text @click="emit('show-evidence')">
        数据证据
      </el-button>
      <el-button v-if="canChat" text @click="emit('new-session')">新建会话</el-button>
    </div>
  </div>
</template>

<style scoped>
  .chat-header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    gap: 8px;
    padding: 12px 20px;
    border-bottom: 1px solid var(--app-border);
    flex-shrink: 0;
  }

  .chat-header__left {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  .chat-header__right {
    flex: 1;
    display: flex;
    flex-wrap: wrap;
    justify-content: flex-end;
    align-items: center;
    min-width: 0;
    gap: 4px;
  }

  .chat-header__model-select {
    width: 220px;
    max-width: 100%;
  }

  .chat-header__model-locked {
    flex-shrink: 0;
  }

  .chat-header__datasource-select {
    width: 240px;
    max-width: 100%;
  }

  .chat-header__toggle-btn {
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

  .chat-header__toggle-btn:hover {
    color: var(--app-text-primary);
    background: var(--app-bg-hover);
  }
</style>
