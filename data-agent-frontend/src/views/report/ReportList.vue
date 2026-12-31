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
  import { ref, onMounted } from 'vue';
  import { toRefs } from 'vue';
  import { usePagedList } from '@/composables/usePagedList';
  import { ElMessage, ElMessageBox } from 'element-plus';
  import { useI18n } from 'vue-i18n';
  import { getReports, deleteReport, type ReportResponse } from '@/api/report';
  import { formatDateTime } from '@/utils/dateTime';
  import { buildReportHtml, downloadHtml } from '@/utils/reportTemplate';
  import ReportPreviewDialog from '@/views/report/ReportPreviewDialog.vue';

  const { t } = useI18n();

  const props = defineProps<{
    fixedSessionId?: string;
    embedded?: boolean;
  }>();

  const sessionId = ref('');
  const keyword = ref('');
  const sortOrder = ref<'asc' | 'desc'>('desc');

  const previewVisible = ref(false);
  const previewTitle = ref('');
  const previewContent = ref('');

  const {
    rows: reports,
    loading,
    page: pagination,
    loadPage: fetchReports,
    handlePageChange,
    handleSizeChange,
  } = usePagedList<ReportResponse>(pagination =>
    getReports({
      ...pagination,
      sessionId: props.fixedSessionId || sessionId.value.trim() || undefined,
      keyword: keyword.value.trim() || undefined,
      sortOrder: sortOrder.value,
    }),
  );
  const { page, pageSize, total } = toRefs(pagination);

  function handleSearch() {
    page.value = 1;
    fetchReports();
  }

  function handleReset() {
    if (!props.fixedSessionId) {
      sessionId.value = '';
    }
    keyword.value = '';
    sortOrder.value = 'desc';
    page.value = 1;
    fetchReports();
  }

  function handlePreview(row: ReportResponse) {
    previewTitle.value = row.title;
    previewContent.value = row.content;
    previewVisible.value = true;
  }

  async function handleDelete(row: ReportResponse) {
    try {
      await ElMessageBox.confirm(
        t('asset.report.deleteConfirm', { title: row.title }),
        t('common.tip'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
      await deleteReport(row.id);
      ElMessage.success(t('common.deleteSuccess'));
      fetchReports();
    } catch {
      // 用户取消或错误已由拦截器处理
    }
  }

  function handleExport(row: ReportResponse) {
    const html = buildReportHtml(row.title, row.content);
    downloadHtml(`${row.title || 'report'}.html`, html);
    ElMessage.success(t('asset.report.exportSuccess'));
  }

  onMounted(() => {
    fetchReports();
  });
</script>

<template>
  <div>
    <div v-if="!embedded" class="page-header">
      <h2 class="page-title">{{ t('asset.report.title') }}</h2>
    </div>

    <div class="search-bar">
      <el-input
        v-if="!fixedSessionId"
        v-model="sessionId"
        placeholder="Session ID"
        clearable
        style="width: 240px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="keyword"
        :placeholder="t('asset.report.keyword')"
        clearable
        style="width: 200px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="sortOrder" style="width: 100px" @change="handleSearch">
        <el-option :label="t('asset.report.sortDesc')" value="desc" />
        <el-option :label="t('asset.report.sortAsc')" value="asc" />
      </el-select>
      <el-button type="primary" :loading="loading" @click="handleSearch">
        {{ t('asset.report.search') }}
      </el-button>
      <el-button @click="handleReset">{{ t('common.reset') }}</el-button>
    </div>

    <el-table v-loading="loading" :data="reports" style="width: 100%">
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column
        :label="t('asset.report.columns.title')"
        prop="title"
        min-width="180"
        show-overflow-tooltip
      />
      <el-table-column prop="sessionId" label="Session ID" width="260" show-overflow-tooltip />
      <el-table-column :label="t('asset.report.columns.createdAt')" width="180">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column :label="t('asset.report.columns.updatedAt')" width="180">
        <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="280" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="handlePreview(row)">
            {{ t('common.preview') }}
          </el-button>
          <el-button link type="success" @click="handleExport(row)">
            {{ t('asset.report.export') }}
          </el-button>
          <el-button
            v-permission="'asset:report:delete'"
            link
            type="danger"
            @click="handleDelete(row)"
          >
            {{ t('common.delete') }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="!loading && reports.length === 0" class="empty-tip">
      {{ t('asset.report.empty') }}
    </div>

    <div v-if="total > 0" class="pagination-wrap">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="pageSize"
        :total="total"
        :page-sizes="[5, 10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </div>

    <ReportPreviewDialog
      v-model:visible="previewVisible"
      :title="previewTitle"
      :content="previewContent"
    />
  </div>
</template>
