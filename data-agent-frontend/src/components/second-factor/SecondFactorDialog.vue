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
  import { computed, ref, watch } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { useSecondFactorStore } from '@/stores/secondFactor';
  import {
    passkeyAuthenticationOptions,
    verifyPasskeyAssertion,
    verifyRecoveryCode,
    verifyTotp,
  } from '@/api/secondFactor';
  import { getPasskeyAssertion, passkeySupported } from '@/utils/passkey';

  type VerifyMode = 'totp' | 'passkey' | 'recovery';

  const { t } = useI18n();
  const store = useSecondFactorStore();
  const mode = ref<VerifyMode>('totp');
  const code = ref('');
  const loading = ref(false);
  const errorMessage = ref('');

  const status = computed(() => store.status);
  const hasTotp = computed(() => Boolean(status.value?.totpEnabled));
  const hasPasskey = computed(
    () => Boolean(status.value?.passkeyEnabled) && (status.value?.passkeys.length ?? 0) > 0,
  );
  const hasRecovery = computed(() => (status.value?.recoveryCodeCount ?? 0) > 0);
  const showRecovery = computed(() => hasRecovery.value && store.dialogAllowsRecovery);
  const canPasskey = computed(() => hasPasskey.value && passkeySupported());
  const activeMode = computed<VerifyMode | null>(() => {
    if (mode.value === 'totp' && hasTotp.value) return 'totp';
    if (mode.value === 'passkey' && canPasskey.value) return 'passkey';
    if (mode.value === 'recovery' && showRecovery.value) return 'recovery';
    return null;
  });

  watch(
    () => store.dialogVisible,
    async visible => {
      if (!visible) return;
      code.value = '';
      errorMessage.value = '';
      loading.value = false;
      await store.refreshStatus();
      if (hasTotp.value) mode.value = 'totp';
      else if (canPasskey.value) mode.value = 'passkey';
      else if (showRecovery.value) mode.value = 'recovery';
    },
  );

  function applyStepUp(token: string, expiresAt: string) {
    store.setStepUpToken(token, expiresAt);
    store.completeStepUp(true);
  }

  async function submitTotp() {
    if (!code.value.trim() || loading.value) return;
    loading.value = true;
    errorMessage.value = '';
    try {
      const result = await verifyTotp(code.value.trim());
      applyStepUp(result.token, result.expiresAt);
    } catch (error) {
      errorMessage.value = (error as Error).message;
    } finally {
      loading.value = false;
    }
  }

  async function submitRecovery() {
    if (!code.value.trim() || loading.value) return;
    loading.value = true;
    errorMessage.value = '';
    try {
      const result = await verifyRecoveryCode(code.value.trim());
      applyStepUp(result.token, result.expiresAt);
    } catch (error) {
      errorMessage.value = (error as Error).message;
    } finally {
      loading.value = false;
    }
  }

  async function submitPasskey() {
    if (loading.value) return;
    loading.value = true;
    errorMessage.value = '';
    try {
      const options = await passkeyAuthenticationOptions();
      const credential = await getPasskeyAssertion(options);
      const result = await verifyPasskeyAssertion({
        challengeToken: options.challengeToken,
        credential,
      });
      applyStepUp(result.token, result.expiresAt);
    } catch (error) {
      errorMessage.value = (error as Error).message;
    } finally {
      loading.value = false;
    }
  }

  function submitActive() {
    if (activeMode.value === 'totp') void submitTotp();
    else if (activeMode.value === 'passkey') void submitPasskey();
    else if (activeMode.value === 'recovery') void submitRecovery();
  }

  function cancel() {
    store.completeStepUp(false);
  }
</script>

<template>
  <el-dialog
    :model-value="store.dialogVisible"
    :title="t('system.secondFactor.verifyTitle')"
    width="440px"
    :close-on-click-modal="false"
    :close-on-press-escape="false"
    @close="cancel"
  >
    <div class="verify-body">
      <el-alert
        v-if="errorMessage"
        :title="errorMessage"
        type="error"
        :closable="false"
        show-icon
      />
      <div class="verify-methods">
        <el-radio-group v-if="hasTotp || canPasskey || showRecovery" v-model="mode">
          <el-radio-button v-if="hasTotp" value="totp">
            {{ t('system.secondFactor.totp') }}
          </el-radio-button>
          <el-radio-button v-if="canPasskey" value="passkey">
            {{ t('system.secondFactor.passkey') }}
          </el-radio-button>
          <el-radio-button v-if="showRecovery" value="recovery">
            {{ t('system.secondFactor.recoveryCode') }}
          </el-radio-button>
        </el-radio-group>
      </div>
      <template v-if="mode === 'totp' && hasTotp">
        <el-input
          v-model="code"
          maxlength="6"
          :placeholder="t('system.secondFactor.totpPlaceholder')"
          @keyup.enter="submitTotp"
        />
      </template>
      <template v-else-if="mode === 'recovery' && showRecovery">
        <el-input
          v-model="code"
          maxlength="16"
          :placeholder="t('system.secondFactor.recoveryPlaceholder')"
          @keyup.enter="submitRecovery"
        />
      </template>
      <template v-else-if="mode === 'passkey' && canPasskey">
        <p class="verify-hint">{{ t('system.secondFactor.passkeyHint') }}</p>
      </template>
      <p v-else class="verify-hint">
        {{
          hasRecovery && !store.dialogAllowsRecovery
            ? t('system.secondFactor.recoveryManagementOnly')
            : t('system.secondFactor.noMethod')
        }}
      </p>
    </div>
    <template #footer>
      <div class="verify-actions">
        <el-button @click="cancel">{{ t('common.cancel') }}</el-button>
        <el-button v-if="activeMode" type="primary" :loading="loading" @click="submitActive">
          {{
            activeMode === 'passkey'
              ? t('system.secondFactor.verifyPasskey')
              : t('system.secondFactor.verify')
          }}
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped>
  .verify-body {
    display: flex;
    flex-direction: column;
    gap: 16px;
  }

  .verify-methods {
    display: flex;
    justify-content: center;
  }

  .verify-actions {
    display: flex;
    justify-content: flex-end;
    gap: 8px;
  }

  .verify-hint {
    margin: 0;
    color: var(--app-text-secondary);
    font-size: 13px;
    text-align: center;
  }
</style>
