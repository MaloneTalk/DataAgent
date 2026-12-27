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
  const tableColumns = ref<Record<string, sysRoleApi.TableColumnTypes>>(Object.create(null));
  const blacklistedColumns = ref<Record<string, string[]>>(Object.create(null));
  const savingPerm = ref(false);
  const loadedScope = ref<{ roleId: number; datasourceId: number; scopeVersion: string } | null>(
    null,
  );
  // 清理语义元数据后，旧授权可能已没有对应的复选框，必须由管理员显式移除。
  const staleGrants = computed(() => {
    const available = new Set(allTables.value.map(table => table.tableName));
    const stale: { table: string; column?: string }[] = [];
    for (const table of checkedTables.value) {
      if (!available.has(table)) {
        stale.push({ table });
        continue;
      }
      const columns = tableColumns.value[table] ?? {};
      for (const column of blacklistedColumns.value[table] ?? []) {
        if (!Object.prototype.hasOwnProperty.call(columns, column)) stale.push({ table, column });
      }
    }
    return stale;
  });
  const canSave = computed(
    () =>
      permVisible.value &&
      !permLoading.value &&
      !savingPerm.value &&
      loadedScope.value !== null &&
      loadedScope.value.roleId === props.roleId &&
      loadedScope.value.datasourceId === selectedDs.value &&
      staleGrants.value.length === 0 &&
      checkedTables.value.every(isComplete),
  );

  function isComplete(table: string) {
    const policy = rowPolicies.value[table];
    if (!policy) return false;
    if (policy.mode === 'ALL') return true;
    return (
      policy.mode === 'FILTERED' &&
      policy.conditions.length > 0 &&
      policy.conditions.every(
        c =>
          sysRoleApi.canFilter(tableColumns.value[table]?.[c.column], c.source) &&
          (c.source === 'CURRENT_USER_ID' ||
            (c.values.length > 0 && c.values.every(v => v.trim()))),
      )
    );
  }

  function removeStaleGrant(table: string, column?: string) {
    if (column === undefined) toggleTable(table, false);
    else
      blacklistedColumns.value[table] = blacklistedColumns.value[table].filter(c => c !== column);
  }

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
    tableColumns.value = Object.create(null);
    blacklistedColumns.value = Object.create(null);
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
        const [tables, scope] = await Promise.all([
          getDatasourceObjects(dsId),
          sysRoleApi.getDataScope(roleId, dsId),
        ]);
        const columns = scope.columnTypes;
        // 只有完整元数据才能判断授权失效，不能把异常响应当成空表或空列名单。
        if (
          !current ||
          !Array.isArray(tables) ||
          !columns ||
          typeof columns !== 'object' ||
          Array.isArray(columns) ||
          !Object.values(columns).every(
            cols => cols && typeof cols === 'object' && !Array.isArray(cols),
          ) ||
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
        tableColumns.value = Object.assign(Object.create(null), columns);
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
      <el-alert
        v-if="staleGrants.length"
        type="warning"
        :title="t('system.dataScope.staleGrants')"
        :closable="false"
      >
        <div v-for="({ table, column }, index) in staleGrants" :key="index">
          {{
            column === undefined
              ? t('system.dataScope.staleTable', { table })
              : t('system.dataScope.staleColumn', { table, column })
          }}
          <el-button
            link
            type="danger"
            :disabled="savingPerm"
            @click="removeStaleGrant(table, column)"
          >
            {{ t('system.dataScope.remove') }}
          </el-button>
        </div>
      </el-alert>
      <el-alert
        v-if="!permLoading && !loadedScope"
        type="error"
        :title="t('errors.loadFailed')"
        :closable="false"
      />
      <div
        v-else-if="!permLoading && !staleGrants.length && allTables.length === 0"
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
            checkedTables.includes(tableName) && Object.keys(tableColumns[tableName] ?? {}).length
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
              v-for="col in Object.keys(tableColumns[tableName])"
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
          :columns="tableColumns[tableName] ?? {}"
          :complete="isComplete(tableName)"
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
