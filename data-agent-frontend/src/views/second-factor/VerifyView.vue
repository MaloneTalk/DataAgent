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
 * limitations under the License.
 -->

<script setup lang="ts">
  import { computed, onMounted, ref } from 'vue';
  import { useRoute } from 'vue-router';
  import { useI18n } from 'vue-i18n';
  import { ElMessage } from 'element-plus';
  import {
    approveVerificationSession,
    fetchVerificationSession,
    type SecondFactorApprovalSession,
  } from '@/api/secondFactor';
  import { useSecondFactorStore } from '@/stores/secondFactor';

  const { t } = useI18n();
  const route = useRoute();
  const store = useSecondFactorStore();
  const sessionId = computed(() =>
    typeof route.query.session === 'string' ? route.query.session : '',
  );
  const session = ref<SecondFactorApprovalSession | null>(null);
  const loading = ref(false);
  const approved = ref(false);
  const errorMessage = ref('');

  onMounted(async () => {
    if (!sessionId.value) {
      errorMessage.value = t('system.secondFactor.verifySessionMissing');
      return;
    }
    try {
      session.value = await fetchVerificationSession(sessionId.value);
      approved.value = session.value.status === 'APPROVED' || session.value.status === 'CONSUMED';
    } catch (error) {
      errorMessage.value = (error as Error).message;
    }
  });

  async function approve() {
    if (!sessionId.value || loading.value) return;
    loading.value = true;
    errorMessage.value = '';
    try {
      const verified = await store.promptStepUp();
      if (!verified) return;
      await approveVerificationSession(sessionId.value);
      approved.value = true;
      ElMessage.success(t('system.secondFactor.verifiedForCli'));
    } catch (error) {
      errorMessage.value = (error as Error).message;
    } finally {
      loading.value = false;
    }
  }
</script>

<template>
  <div class="verify-page">
    <div class="verify-card">
      <h2 class="verify-title">{{ t('system.secondFactor.verifyTitle') }}</h2>
      <el-alert
        v-if="errorMessage"
        :title="errorMessage"
        type="error"
        :closable="false"
        show-icon
      />
      <template v-if="session">
        <p class="verify-desc">{{ t('system.secondFactor.verifyCliDescription') }}</p>
        <div class="verify-code">{{ session.userCode }}</div>
        <el-alert
          v-if="approved"
          type="success"
          :closable="false"
          show-icon
          :title="t('system.secondFactor.verifiedForCli')"
        />
        <el-button v-else type="primary" size="large" :loading="loading" @click="approve">
          {{ t('system.secondFactor.verifyAndApprove') }}
        </el-button>
      </template>
    </div>
  </div>
</template>

<style scoped>
  .verify-page {
    display: flex;
    justify-content: center;
    padding: 40px 20px;
  }

  .verify-card {
    display: flex;
    flex-direction: column;
    gap: 16px;
    width: 100%;
    max-width: 460px;
    padding: 24px;
    border: 1px solid var(--app-border);
    border-radius: 8px;
    background: var(--app-bg-card);
  }

  .verify-title {
    margin: 0;
    text-align: center;
  }

  .verify-desc {
    margin: 0;
    color: var(--app-text-secondary);
    font-size: 13px;
    text-align: center;
  }

  .verify-code {
    padding: 12px;
    border-radius: 6px;
    background: var(--app-bg-hover);
    font-family: monospace;
    font-size: 22px;
    font-weight: 600;
    letter-spacing: 2px;
    text-align: center;
  }
</style>
