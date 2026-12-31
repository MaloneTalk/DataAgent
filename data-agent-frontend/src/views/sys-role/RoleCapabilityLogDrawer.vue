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
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 -->

<script setup lang="ts">
  import { ref, watch } from 'vue';
  import * as api from '@/api/sysRole';
  import type { PermissionDefinition, RoleCapabilityLog } from '@/api/sysRole';
  import { formatDateTime } from '@/utils/dateTime';
  import { useI18n } from 'vue-i18n';
  import { usePermissionLabels } from '@/composables/usePermissionLabels';

  const { t } = useI18n();
  const { permissionName: localizedPermissionName } = usePermissionLabels();
  const props = defineProps<{ roleId: number | null; roleName: string }>();
  const visible = defineModel<boolean>({ required: true });
  const loading = ref(false);
  const logs = ref<RoleCapabilityLog[]>([]);
  const definitions = ref<PermissionDefinition[]>([]);
  const page = ref(1);
  const pageSize = ref(10);
  const total = ref(0);
  let requestId = 0;

  function permissionName(code: string) {
    const fallback = definitions.value.find(item => item.code === code)?.name ?? code;
    return localizedPermissionName(code, fallback);
  }

  function added(log: RoleCapabilityLog) {
    return log.afterCodes.filter(code => !log.beforeCodes.includes(code));
  }

  function removed(log: RoleCapabilityLog) {
    return log.beforeCodes.filter(code => !log.afterCodes.includes(code));
  }

  async function load() {
    if (props.roleId == null) return;
    const currentRequest = ++requestId;
    loading.value = true;
    try {
      const [result, catalog] = await Promise.all([
        api.getCapabilityLogs(props.roleId, page.value, pageSize.value),
        definitions.value.length > 0
          ? Promise.resolve(definitions.value)
          : api.getPermissionCatalog(),
      ]);
      if (currentRequest !== requestId) return;
      logs.value = result.items;
      total.value = result.total;
      definitions.value = catalog;
    } catch {
      // The API interceptor displays request errors.
    } finally {
      if (currentRequest === requestId) loading.value = false;
    }
  }

  watch([visible, () => props.roleId], ([isVisible, roleId]) => {
    requestId++;
    logs.value = [];
    total.value = 0;
    loading.value = false;
    if (!isVisible || roleId == null) return;
    page.value = 1;
    load();
  });

  function handleSizeChange(size: number) {
    pageSize.value = size;
    page.value = 1;
    load();
  }
</script>

<template>
  <el-drawer v-model="visible" :title="t('system.capabilityLog.title', { roleName })" size="760px">
    <el-table v-loading="loading" :data="logs" border stripe>
      <el-table-column :label="t('system.capabilityLog.time')" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column :label="t('system.capabilityLog.operator')" width="140">
        <template #default="{ row }">
          {{
            row.operatorName ||
            t('system.capabilityLog.fallbackOperator', { id: row.operatorId ?? '-' })
          }}
        </template>
      </el-table-column>
      <el-table-column :label="t('system.capabilityLog.changes')" min-width="400">
        <template #default="{ row }">
          <div class="change-line">
            <span class="change-label">{{ t('system.capabilityLog.added') }}</span>
            <el-tag v-for="code in added(row)" :key="code" type="success" size="small">
              {{ permissionName(code) }}
            </el-tag>
            <span v-if="added(row).length === 0" class="empty">{{ t('common.none') }}</span>
          </div>
          <div class="change-line">
            <span class="change-label">{{ t('system.capabilityLog.removed') }}</span>
            <el-tag v-for="code in removed(row)" :key="code" type="danger" size="small">
              {{ permissionName(code) }}
            </el-tag>
            <span v-if="removed(row).length === 0" class="empty">{{ t('common.none') }}</span>
          </div>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="total > 0" class="pagination-wrap">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="load"
        @size-change="handleSizeChange"
      />
    </div>
  </el-drawer>
</template>

<style scoped>
  .change-line {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 6px;
    min-height: 28px;
  }

  .change-label {
    flex-shrink: 0;
    min-width: 56px;
    color: var(--app-text-secondary);
    white-space: nowrap;
  }

  .empty {
    color: var(--app-text-muted);
  }

  .pagination-wrap {
    display: flex;
    justify-content: flex-end;
    margin-top: 16px;
  }
</style>
