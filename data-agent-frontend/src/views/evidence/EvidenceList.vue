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
  import { computed, onMounted, ref, toRefs } from 'vue';
  import { DislikeOutlined, LikeOutlined } from '@ant-design/icons-vue';
  import { useI18n } from 'vue-i18n';
  import { usePagedList } from '@/composables/usePagedList';
  import { getDataEvidence, setSqlFeedback, type DataEvidence, type SqlVote } from '@/api/evidence';
  import { useUserStore } from '@/stores/user';
  import { formatDateTime } from '@/utils/dateTime';
  import ProvenancePanel from '@/views/chat/components/ProvenancePanel.vue';

  const { t } = useI18n();
  const user = useUserStore();
  const voteOptions = [
    { vote: 'UP', icon: LikeOutlined, type: 'primary' },
    { vote: 'DOWN', icon: DislikeOutlined, type: 'danger' },
  ] as const;

  const props = defineProps<{
    fixedSessionId?: string;
  }>();

  const sessionId = ref('');
  const answerId = ref('');
  const selectedId = ref('');
  const saving = ref(false);
  const detailVisible = ref(false);

  const {
    rows,
    loading,
    page: pagination,
    loadPage: fetchEvidence,
    handlePageChange,
    handleSizeChange,
  } = usePagedList<DataEvidence>(pagination =>
    getDataEvidence({
      ...pagination,
      sessionId: props.fixedSessionId || sessionId.value.trim() || undefined,
      answerId: answerId.value.trim() || undefined,
    }),
  );
  const { page, pageSize, total } = toRefs(pagination);
  const selected = computed(() => rows.value.find(row => row.answerId === selectedId.value));
  const canVote = computed(
    () => selected.value?.ownSession && user.hasPermission('asset:evidence:feedback'),
  );

  function search() {
    page.value = 1;
    fetchEvidence();
  }

  function reset() {
    if (!props.fixedSessionId) sessionId.value = '';
    answerId.value = '';
    search();
  }

  function datasourceNames(row: DataEvidence) {
    return (
      row.evidence.datasources
        .map(source => source.name || source.id)
        .join(t('asset.evidence.datasourceSeparator')) || '-'
    );
  }

  function queryCount(row: DataEvidence) {
    return row.evidence.sqlExecutions.filter(sql => sql.status === 'SUCCESS').length;
  }

  function showDetail(row: DataEvidence) {
    selectedId.value = row.answerId;
    detailVisible.value = true;
  }

  function feedbackSummary(row: DataEvidence) {
    const feedback = Object.values(row.sqlFeedback ?? {});
    if (!feedback.length) return '-';
    const up = feedback.filter(entry => entry.vote === 'UP').length;
    const down = feedback.filter(entry => entry.vote === 'DOWN').length;
    return up || down ? t('asset.evidence.voteCount', { up, down }) : t('asset.evidence.NONE');
  }

  async function vote(callId: string, choice: SqlVote) {
    const row = selected.value;
    if (!row || !canVote.value || saving.value) return;
    saving.value = true;
    try {
      const feedback = await setSqlFeedback({
        sessionId: row.sessionId,
        answerId: row.answerId,
        callId,
        vote: row.sqlFeedback[callId].vote === choice ? 'NONE' : choice,
      });
      // 保存期间列表可能已刷新，只更新当前页仍可见的同一条 SQL。
      rows.value = rows.value.map(item => {
        if (item.answerId !== row.answerId || !item.sqlFeedback?.[callId]?.vote) return item;
        return { ...item, sqlFeedback: { ...item.sqlFeedback, [callId]: feedback } };
      });
    } catch {
      // 请求拦截器统一提示，保留原评价。
    } finally {
      saving.value = false;
    }
  }

  onMounted(fetchEvidence);
</script>

<template>
  <div>
    <div v-if="!fixedSessionId" class="page-header">
      <h2 class="page-title">{{ t('asset.evidence.title') }}</h2>
    </div>

    <form
      class="search-bar"
      role="search"
      :aria-label="t('asset.evidence.title')"
      @submit.prevent="search"
    >
      <el-input
        v-if="!fixedSessionId"
        v-model="sessionId"
        aria-label="Session ID"
        placeholder="Session ID"
        clearable
        style="width: 240px"
      />
      <el-input
        v-model="answerId"
        aria-label="Answer ID"
        placeholder="Answer ID"
        clearable
        style="width: 240px"
      />
      <el-button type="primary" native-type="submit" :loading="loading">
        {{ t('asset.evidence.search') }}
      </el-button>
      <el-button @click="reset">{{ t('common.reset') }}</el-button>
    </form>

    <el-table v-loading="loading" :data="rows" style="width: 100%">
      <el-table-column prop="answerId" label="Answer ID" min-width="220" show-overflow-tooltip />
      <el-table-column
        v-if="!fixedSessionId"
        prop="sessionId"
        label="Session ID"
        min-width="220"
        show-overflow-tooltip
      />
      <el-table-column :label="t('common.status')" width="140">
        <template #default="{ row }">
          {{
            row.evidence.status === 'COMPLETE'
              ? t('asset.evidence.statusComplete')
              : t('asset.evidence.statusPartial')
          }}
        </template>
      </el-table-column>
      <el-table-column :label="t('asset.evidence.queryCount')" width="130">
        <template #default="{ row }">{{ queryCount(row) }}</template>
      </el-table-column>
      <el-table-column :label="t('asset.evidence.feedback')" width="160">
        <template #default="{ row }">{{ feedbackSummary(row) }}</template>
      </el-table-column>
      <el-table-column
        :label="t('asset.evidence.datasource')"
        min-width="140"
        show-overflow-tooltip
      >
        <template #default="{ row }">{{ datasourceNames(row) }}</template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="90" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="showDetail(row)">{{ t('common.view') }}</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="!loading && rows.length === 0" class="empty-tip">
      {{ t('asset.evidence.empty') }}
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

    <el-dialog
      v-model="detailVisible"
      :title="t('asset.evidence.detailTitle')"
      append-to-body
      width="min(900px, 95vw)"
      top="30px"
      @closed="selectedId = ''"
    >
      <ProvenancePanel
        v-if="selected"
        :provenance="selected.evidence"
        :sql-feedback="selected.sqlFeedback"
      >
        <template #sql-feedback="{ callId, feedback, position }">
          <div class="sql-feedback">
            <el-button-group
              v-if="canVote"
              role="group"
              :aria-label="t('asset.evidence.rateSql', { position })"
              size="small"
            >
              <el-button
                v-for="option in voteOptions"
                :key="option.vote"
                :icon="option.icon"
                :disabled="saving"
                :aria-pressed="feedback.vote === option.vote"
                :type="feedback.vote === option.vote ? option.type : 'default'"
                :title="
                  feedback.vote === option.vote
                    ? t('asset.evidence.undo')
                    : t('asset.evidence.' + option.vote)
                "
                @click="vote(callId, option.vote)"
              >
                {{ t('asset.evidence.' + option.vote) }}
              </el-button>
            </el-button-group>
            <span v-else>{{ t('asset.evidence.' + feedback.vote) }}</span>
            <time v-if="feedback.updatedAt" :datetime="formatDateTime(feedback.updatedAt)">
              {{ formatDateTime(feedback.updatedAt) }}
            </time>
          </div>
        </template>
      </ProvenancePanel>
    </el-dialog>
  </div>
</template>

<style scoped>
  .sql-feedback {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 8px;
    color: var(--app-text-secondary);
  }
</style>
