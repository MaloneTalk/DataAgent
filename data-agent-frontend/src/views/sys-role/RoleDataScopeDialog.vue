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
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 -->

<script setup lang="ts">
  import { computed, ref, watch } from 'vue';
  import { ElMessage } from 'element-plus';
  import * as sysRoleApi from '@/api/sysRole';
  import { getDatasourceList, getDatasourceObjects, type DatasourceObject } from '@/api/datasource';
  import RowPolicyEditor from './RowPolicyEditor.vue';
  import { useDatasourceSelection } from '@/composables/useDatasourceSelection';
  import { useI18n } from 'vue-i18n';
  const { t } = useI18n();
  // ── Permission dialog ──
  const permVisible = defineModel<boolean>({ required: true });
  const props = defineProps<{ roleId: number | null; roleName: string }>();
  const permLoading = ref(false);
  const {
    list: datasources,
    selectedDatasourceId: selectedDs,
    fetchList,
  } = useDatasourceSelection(getDatasourceList);
  const revision = ref(0);
  const rowPolicies = ref<Record<string, sysRoleApi.RowPolicy>>(Object.create(null));
  const allTables = ref<DatasourceObject[]>([]);
  const checkedTables = ref<string[]>([]);
  const savingPerm = ref(false);
  const loadedScope = ref<{ roleId: number; datasourceId: number; scopeVersion: string } | null>(
    null,
  );
  const canSave = computed(
    () =>
      permVisible.value &&
      !permLoading.value &&
      !savingPerm.value &&
      loadedScope.value !== null &&
      loadedScope.value.roleId === props.roleId &&
      loadedScope.value.datasourceId === selectedDs.value &&
      checkedTables.value.every(table => isComplete(rowPolicies.value[table])),
  );

  function isComplete(policy?: sysRoleApi.RowPolicy) {
    if (!policy) return false;
    if (policy.mode === 'ALL') return true;
    return (
      policy.mode === 'FILTERED' &&
      policy.conditions.length > 0 &&
      policy.conditions.every(
        c =>
          c.column &&
          (c.source === 'CURRENT_USER_ID' ||
            (c.values.length > 0 && c.values.every(v => v.trim()))),
      )
    );
  }

  // Column-level state: tableName → all columns, tableName → blacklisted columns
  const tableColumns = ref<Record<string, string[]>>({});
  const blacklistedColumns = ref<Record<string, string[]>>({});

  function toggleTable(tableName: string, checked: boolean) {
    if (checked) {
      if (!checkedTables.value.includes(tableName)) {
        checkedTables.value.push(tableName);
        blacklistedColumns.value[tableName] ??= [];
      }
    } else {
      // 取消后重新勾选时保留原有行列限制，只提交最终勾选的表。
      checkedTables.value = checkedTables.value.filter(t => t !== tableName);
    }
  }

  function resetPermissions() {
    loadedScope.value = null;
    allTables.value = [];
    checkedTables.value = [];
    tableColumns.value = {};
    blacklistedColumns.value = {};
    rowPolicies.value = Object.create(null);
  }

  watch(permVisible, async value => {
    if (!value) return;
    selectedDs.value = undefined;
    resetPermissions();
    datasources.value = [];
    await fetchList();
  });

  watch(
    [selectedDs, () => props.roleId, permVisible, revision],
    async ([dsId, roleId, visible], _previous, onCleanup) => {
      let current = true;
      onCleanup(() => {
        current = false;
      });
      resetPermissions();
      if (!visible || dsId == null || roleId == null) {
        permLoading.value = false;
        return;
      }
      permLoading.value = true;
      try {
        const [tables, scope, columns] = await Promise.all([
          getDatasourceObjects(dsId),
          sysRoleApi.getDataScope(roleId, dsId),
          sysRoleApi.getAllTableColumns(dsId),
        ]);
        // 授权必须一次加载完整，旧接口响应和缺失的行规则都不能作为空授权提交。
        if (
          !current ||
          scope.datasourceId !== dsId ||
          !scope.scopeVersion ||
          !scope.tableNames.every(
            table =>
              Array.isArray(scope.hiddenColumns[table]) && Boolean(scope.rowPolicies[table]?.mode),
          )
        )
          return;
        allTables.value = tables;
        checkedTables.value = scope.tableNames;
        tableColumns.value = columns;
        blacklistedColumns.value = Object.assign(Object.create(null), scope.hiddenColumns);
        rowPolicies.value = Object.assign(Object.create(null), scope.rowPolicies);
        loadedScope.value = { roleId, datasourceId: dsId, scopeVersion: scope.scopeVersion };
      } catch {
        if (!current) return;
        resetPermissions();
      } finally {
        if (current) permLoading.value = false;
      }
    },
  );

  async function savePerm() {
    if (!canSave.value || !loadedScope.value || props.roleId == null || selectedDs.value == null)
      return;
    const roleId = props.roleId;
    const datasourceId = selectedDs.value;
    const tableNames = [...checkedTables.value];
    const hidden = Object.fromEntries(
      tableNames.map(table => [table, [...(blacklistedColumns.value[table] || [])]]),
    );
    savingPerm.value = true;
    try {
      await sysRoleApi.saveDataScope(roleId, {
        datasourceId,
        tableNames,
        hiddenColumns: hidden,
        rowPolicies: Object.fromEntries(tableNames.map(table => [table, rowPolicies.value[table]])),
        scopeVersion: loadedScope.value.scopeVersion,
      });

      if (roleId === props.roleId && datasourceId === selectedDs.value) revision.value++;
      ElMessage.success(t('system.dataScope.saved'));
    } catch {
      /* toast handled */
    } finally {
      savingPerm.value = false;
    }
  }
</script>
<template>
  <!-- Permission dialog -->
  <el-dialog
    v-model="permVisible"
    :title="t('system.dataScope.title', { roleName: props.roleName })"
    width="min(840px, 94vw)"
    :close-on-click-modal="false"
  >
    <el-form label-width="auto">
      <el-form-item :label="t('system.dataScope.datasource')">
        <el-select
          v-model="selectedDs"
          :disabled="savingPerm"
          :placeholder="t('system.dataScope.datasourcePlaceholder')"
          clearable
          style="width: 100%"
        >
          <el-option v-for="ds in datasources" :key="ds.id" :value="ds.id" :label="ds.name" />
        </el-select>
      </el-form-item>
    </el-form>
    <div
      v-if="selectedDs"
      v-loading="permLoading"
      style="margin-top: 8px; max-height: 50vh; overflow-y: auto"
    >
      <div
        v-if="!permLoading && allTables.length === 0"
        style="color: var(--app-text-muted); padding: 16px 0"
      >
        {{ t('system.dataScope.emptyTables') }}
      </div>
      <div
        v-for="{ tableName, objectType } in allTables"
        :key="tableName"
        style="
          margin-bottom: 8px;
          border: 1px solid var(--app-border);
          border-radius: 6px;
          padding: 8px 12px;
        "
      >
        <el-checkbox
          :disabled="savingPerm"
          :model-value="checkedTables.includes(tableName)"
          @change="(val: boolean) => toggleTable(tableName, val)"
          style="font-weight: 600"
        >
          {{ tableName }}
          <el-tag size="small" :type="objectType === 'VIEW' ? 'warning' : 'info'">
            {{ objectType === 'VIEW' ? t('system.dataScope.view') : t('system.dataScope.table') }}
          </el-tag>
        </el-checkbox>
        <div
          v-if="
            checkedTables.includes(tableName) &&
            tableColumns[tableName] &&
            tableColumns[tableName].length > 0
          "
          style="
            margin-top: 6px;
            margin-left: 24px;
            padding: 6px 0;
            border-top: 1px dashed var(--app-border);
          "
        >
          <div style="font-size: 12px; color: var(--app-text-muted); margin-bottom: 4px">
            {{ t('system.dataScope.hiddenColumns') }}
          </div>
          <el-checkbox-group v-model="blacklistedColumns[tableName]" :disabled="savingPerm">
            <el-checkbox
              v-for="col in tableColumns[tableName]"
              :key="col"
              :value="col"
              style="margin-right: 24px; margin-bottom: 2px"
            >
              {{ col }}
            </el-checkbox>
          </el-checkbox-group>
        </div>
        <div
          v-else-if="checkedTables.includes(tableName)"
          style="margin-top: 4px; margin-left: 24px; font-size: 12px; color: var(--app-text-muted)"
        >
          {{ t('system.dataScope.noColumns') }}
        </div>
        <RowPolicyEditor
          v-if="checkedTables.includes(tableName)"
          v-model="rowPolicies[tableName]"
          :columns="tableColumns[tableName] ?? []"
          :complete="isComplete(rowPolicies[tableName])"
          :disabled="savingPerm"
        />
      </div>
      <div style="margin-top: 16px">
        <el-button type="primary" :loading="savingPerm" :disabled="!canSave" @click="savePerm">
          {{ t('system.dataScope.save') }}
        </el-button>
      </div>
    </div>
    <div v-else style="color: var(--app-text-muted); padding: 16px 0">
      {{ t('system.dataScope.selectDatasource') }}
    </div>
  </el-dialog>
</template>
