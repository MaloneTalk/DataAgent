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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 -->

<script setup lang="ts">
  import { ref, watch } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { getTableSemanticPage, type TableSemanticInfo } from '@/api/semantic';
  import { useUserStore } from '@/stores/user';

  const { t } = useI18n();
  const tableId = defineModel<number | undefined>();
  const props = defineProps<{ datasourceId: number | undefined }>();
  const tables = ref<TableSemanticInfo[]>([]);
  const loading = ref(false);
  const error = ref('');
  const user = useUserStore();

  watch(
    () => props.datasourceId,
    async (datasourceId, _, onCleanup) => {
      let active = true;
      onCleanup(() => {
        active = false;
      });
      tables.value = [];
      error.value = '';
      if (datasourceId === undefined) return;
      if (!user.hasPermission('semantic:table:read')) {
        error.value = t('metric.sourceTable.noPermission');
        return;
      }
      loading.value = true;
      try {
        const items: TableSemanticInfo[] = [];
        for (let page = 1; ; page++) {
          const result = await getTableSemanticPage({ datasourceId, page, pageSize: 100 });
          if (!active) return;
          items.push(
            ...result.items.filter(
              table => table.id !== null && table.hasPhysicalTable && table.isVisible,
            ),
          );
          if (!result.hasNext) break;
        }
        tables.value = items;
      } catch (cause) {
        if (active) error.value = (cause as Error).message;
      } finally {
        if (active) loading.value = false;
      }
    },
    { immediate: true },
  );
</script>

<template>
  <el-select
    v-model="tableId"
    filterable
    clearable
    :loading="loading"
    :placeholder="t('metric.sourceTable.placeholder')"
  >
    <el-option
      v-for="table in tables"
      :key="table.id!"
      :value="table.id!"
      :label="
        table.tableDescription
          ? t('metric.sourceTable.optionWithDescription', {
              name: table.tableName,
              description: table.tableDescription,
            })
          : table.tableName
      "
    />
  </el-select>
  <div v-if="error" class="semantic-error-tip">
    {{ t('metric.sourceTable.loadFailed', { error }) }}
  </div>
</template>
