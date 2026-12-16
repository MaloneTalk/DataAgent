<!--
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
 -->

<script setup lang="ts">
  import { computed, ref } from 'vue';
  import { useUserStore } from '@/stores/user';
  import ModelConfigPanel from './components/ModelConfigPanel.vue';
  import ModelEndpointPanel from './components/ModelEndpointPanel.vue';

  const userStore = useUserStore();
  const canChat = computed(() => userStore.hasPermission('analysis:chat:use'));
  const canReadShared = computed(() => userStore.hasPermission('sys:model:read'));
  const canUpdateShared = computed(() => userStore.hasPermission('sys:model:update'));
  const canStatusShared = computed(() => userStore.hasPermission('sys:model:set-status'));

  const activeTab = ref(canChat.value ? 'mine' : canReadShared.value ? 'shared' : 'endpoint');
</script>

<template>
  <div>
    <div class="page-header">
      <h2 class="page-title">模型配置</h2>
    </div>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="API Key 仅保存在服务端，不会在列表或详情中返回"
      description="模型接入地址由拥有全局模型配置权限的用户统一维护；普通用户添加私有模型时只能选择已启用的接入点，填写模型名称和 API Key。创建会话后模型不可切换。"
      class="model-tip"
    />

    <el-tabs v-model="activeTab">
      <el-tab-pane v-if="canChat" label="我的模型" name="mine">
        <ModelConfigPanel
          scope="mine"
          :active="activeTab === 'mine'"
          :can-update="canChat"
          :can-set-status="canChat"
          :can-test="canChat"
        />
      </el-tab-pane>
      <el-tab-pane v-if="canReadShared" label="全局模型配置" name="shared">
        <ModelConfigPanel
          scope="shared"
          :active="activeTab === 'shared'"
          :can-update="canUpdateShared"
          :can-set-status="canStatusShared"
          :can-test="canUpdateShared"
        />
      </el-tab-pane>
      <el-tab-pane v-if="canReadShared" label="模型接入点" name="endpoint">
        <ModelEndpointPanel
          :active="activeTab === 'endpoint'"
          :can-update="canUpdateShared"
          :can-set-status="canStatusShared"
        />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<style scoped>
  .model-tip {
    margin-bottom: 16px;
  }
</style>
