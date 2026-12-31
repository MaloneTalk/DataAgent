<!--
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
 -->

<script setup lang="ts">
  import { computed, ref } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { useUserStore } from '@/stores/user';
  import ModelConfigPanel from './components/ModelConfigPanel.vue';
  import ModelEndpointPanel from './components/ModelEndpointPanel.vue';

  const { t } = useI18n();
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
      <h2 class="page-title">{{ t('model.title') }}</h2>
    </div>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      :title="t('model.tip.title')"
      :description="t('model.tip.description')"
      class="model-tip"
    />

    <el-tabs v-model="activeTab">
      <el-tab-pane v-if="canChat" :label="t('model.tabs.mine')" name="mine">
        <ModelConfigPanel
          scope="mine"
          :active="activeTab === 'mine'"
          :can-update="canChat"
          :can-set-status="canChat"
          :can-test="canChat"
        />
      </el-tab-pane>
      <el-tab-pane v-if="canReadShared" :label="t('model.tabs.shared')" name="shared">
        <ModelConfigPanel
          scope="shared"
          :active="activeTab === 'shared'"
          :can-update="canUpdateShared"
          :can-set-status="canStatusShared"
          :can-test="canUpdateShared"
        />
      </el-tab-pane>
      <el-tab-pane v-if="canReadShared" :label="t('model.tabs.endpoint')" name="endpoint">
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
