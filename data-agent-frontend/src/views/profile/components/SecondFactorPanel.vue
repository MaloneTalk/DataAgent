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
  import { ElMessage, ElMessageBox } from 'element-plus';
  import { useI18n } from 'vue-i18n';
  import QRCode from 'qrcode';
  import { useSecondFactorStore } from '@/stores/secondFactor';
  import { useUserStore } from '@/stores/user';
  import {
    confirmTotp,
    disableTotp,
    fetchTotpEnrollment,
    passkeyRegistrationOptions,
    regenerateRecoveryCodes,
    removePasskey,
    setupTotp,
    updateSecondFactorPreference,
    verifyPasskeyRegistration,
  } from '@/api/secondFactor';
  import { createPasskeyCredential, passkeySupported } from '@/utils/passkey';
  import { ApiError } from '@/api/request';
  import { downloadBlob } from '@/utils/download';

  const { t } = useI18n();
  const store = useSecondFactorStore();
  const userStore = useUserStore();
  const loadingAction = ref<string | null>(null);
  const busy = computed(() => loadingAction.value !== null);
  const totpDialogVisible = ref(false);
  const totpDialogMode = ref<'setup' | 'view'>('setup');
  const totpSetup = ref<{ secret: string; otpauthUri: string } | null>(null);
  const totpQr = ref('');
  const totpCode = ref('');
  const recoveryCodesVisible = ref(false);
  const recoveryCodes = ref<string[]>([]);

  const status = computed(() => store.status);
  const hasFactor = computed(
    () =>
      Boolean(status.value?.totpEnabled) ||
      (Boolean(status.value?.passkeyEnabled) && (status.value?.passkeys.length ?? 0) > 0),
  );
  const passkeyAvailable = computed(
    () => Boolean(status.value?.passkeyEnabled) && passkeySupported(),
  );
  const personalPreferenceDesc = computed(() =>
    status.value?.passkeyEnabled
      ? t('system.secondFactor.personalPreferenceDesc')
      : t('system.secondFactor.personalPreferenceDescNoPasskey'),
  );
  const totpDisabledDesc = computed(() =>
    status.value?.passkeyEnabled
      ? t('system.secondFactor.totpDisabledDesc')
      : t('system.secondFactor.totpDisabledDescNoPasskey'),
  );
  const forcedHint = computed(() => {
    if (status.value?.forcedBy === 'SUPER_ADMIN') {
      return t('system.secondFactor.setupReasonSuperAdmin');
    }
    if (status.value?.forcedBy === 'ROLE') {
      return status.value.roleName
        ? t('system.secondFactor.setupReasonRole', { role: status.value.roleName })
        : t('system.secondFactor.setupReasonRoleNoName');
    }
    return t('system.secondFactor.roleForcedHint');
  });

  onMounted(() => {
    void store.refreshStatus();
  });

  async function ensureProof(allowRecovery = true): Promise<{ password?: string } | null> {
    if (hasFactor.value) {
      if (store.getStepUpToken()) return {};
      const verified = await store.promptStepUp({ allowRecovery });
      return verified ? {} : null;
    }
    try {
      const result = await ElMessageBox.prompt(
        t('system.secondFactor.passwordPrompt'),
        t('system.secondFactor.passwordTitle'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          inputType: 'password',
          inputPlaceholder: t('system.secondFactor.passwordPlaceholder'),
          inputValidator: value => Boolean(value) || t('system.secondFactor.passwordRequired'),
        },
      );
      return { password: result.value };
    } catch {
      return null;
    }
  }

  function showRecoveryCodes(codes: string[]) {
    if (!codes.length) return;
    recoveryCodes.value = codes;
    recoveryCodesVisible.value = true;
  }

  async function copyRecoveryCodes() {
    try {
      await navigator.clipboard.writeText(recoveryCodes.value.join('\n'));
      ElMessage.success(t('system.secondFactor.recoveryCopied'));
    } catch {
      ElMessage.error(t('system.secondFactor.copyFailed'));
    }
  }

  function exportRecoveryCodes() {
    const username = userStore.userInfo?.username?.trim();
    const safeUsername = username ? username.replace(/[\\/:*?"<>|\s]+/g, '_') : '';
    const content =
      (username ? `Username: ${username}\n\n` : '') + recoveryCodes.value.join('\n') + '\n';
    const filename = safeUsername
      ? `data-agent-recovery-codes-${safeUsername}.txt`
      : 'data-agent-recovery-codes.txt';
    downloadBlob(filename, new Blob([content], { type: 'text/plain;charset=utf-8' }));
  }

  async function startTotpSetup() {
    if (busy.value) return;
    const proof = await ensureProof();
    if (!proof) return;
    loadingAction.value = 'totp-setup';
    try {
      totpSetup.value = await setupTotp(proof.password);
      totpQr.value = await QRCode.toDataURL(totpSetup.value.otpauthUri, { width: 220 });
      totpCode.value = '';
      totpDialogMode.value = 'setup';
      totpDialogVisible.value = true;
    } catch {
      // 错误由请求层提示
    } finally {
      loadingAction.value = null;
    }
  }

  async function viewTotpEnrollment() {
    if (busy.value) return;
    const proof = await ensureProof(false);
    if (!proof) return;
    loadingAction.value = 'totp-view';
    try {
      totpSetup.value = await fetchTotpEnrollment();
      totpQr.value = await QRCode.toDataURL(totpSetup.value.otpauthUri, { width: 220 });
      totpCode.value = '';
      totpDialogMode.value = 'view';
      totpDialogVisible.value = true;
    } catch {
      // 错误由请求层提示
    } finally {
      loadingAction.value = null;
    }
  }

  async function submitTotpConfirm() {
    if (!totpCode.value.trim() || busy.value) return;
    loadingAction.value = 'totp-confirm';
    try {
      const codes = await confirmTotp(totpCode.value.trim());
      totpDialogVisible.value = false;
      ElMessage.success(t('system.secondFactor.totpEnabled'));
      await store.refreshStatus();
      showRecoveryCodes(codes);
    } catch {
      // 错误由请求层提示
    } finally {
      loadingAction.value = null;
    }
  }

  async function onDisableTotp() {
    if (busy.value) return;
    try {
      await ElMessageBox.confirm(t('system.secondFactor.disableTotpConfirm'), t('common.tip'), {
        confirmButtonText: t('common.confirm'),
        cancelButtonText: t('common.cancel'),
        type: 'warning',
      });
    } catch {
      return;
    }
    const proof = await ensureProof();
    if (!proof) return;
    loadingAction.value = 'totp-disable';
    try {
      await disableTotp(proof.password);
      ElMessage.success(t('system.secondFactor.totpDisabled'));
      await store.refreshStatus();
    } catch {
      // 错误由请求层提示
    } finally {
      loadingAction.value = null;
    }
  }

  async function addPasskey() {
    if (busy.value) return;
    const proof = await ensureProof();
    if (!proof) return;
    const name = await ElMessageBox.prompt(
      t('system.secondFactor.passkeyNamePrompt'),
      t('system.secondFactor.passkeyNameTitle'),
      {
        confirmButtonText: t('common.confirm'),
        cancelButtonText: t('common.cancel'),
        inputPlaceholder: t('system.secondFactor.passkeyNamePlaceholder'),
        inputValue: `Passkey ${new Date().toLocaleDateString()}`,
        inputValidator: value =>
          Boolean(value?.trim()) || t('system.secondFactor.passkeyNameRequired'),
      },
    )
      .then(result => result.value.trim())
      .catch(() => '');
    if (!name) return;
    loadingAction.value = 'passkey-add';
    try {
      const options = await passkeyRegistrationOptions(proof.password);
      const credential = await createPasskeyCredential(options);
      const result = await verifyPasskeyRegistration({
        challengeToken: options.challengeToken,
        name,
        credential,
      });
      ElMessage.success(t('system.secondFactor.passkeyAdded'));
      await store.refreshStatus();
      showRecoveryCodes(result.recoveryCodes);
    } catch (error) {
      if (!(error instanceof ApiError)) {
        ElMessage.error((error as Error).message);
      }
    } finally {
      loadingAction.value = null;
    }
  }

  async function onRemovePasskey(id: number) {
    if (busy.value) return;
    try {
      await ElMessageBox.confirm(t('system.secondFactor.removePasskeyConfirm'), t('common.tip'), {
        confirmButtonText: t('common.confirm'),
        cancelButtonText: t('common.cancel'),
        type: 'warning',
      });
    } catch {
      return;
    }
    const proof = await ensureProof();
    if (!proof) return;
    loadingAction.value = `passkey-remove:${id}`;
    try {
      await removePasskey(id, proof.password);
      ElMessage.success(t('system.secondFactor.passkeyRemoved'));
      await store.refreshStatus();
    } catch {
      // 错误由请求层提示
    } finally {
      loadingAction.value = null;
    }
  }

  async function onRegenerateRecoveryCodes() {
    if (busy.value) return;
    const proof = await ensureProof();
    if (!proof) return;
    loadingAction.value = 'recovery';
    try {
      const codes = await regenerateRecoveryCodes(proof.password);
      await store.refreshStatus();
      showRecoveryCodes(codes);
    } catch {
      // 错误由请求层提示
    } finally {
      loadingAction.value = null;
    }
  }

  async function onTogglePreference(enabled: boolean) {
    if (busy.value || !status.value || status.value.roleForced) return;
    const proof = await ensureProof(false);
    if (!proof) return;
    loadingAction.value = 'preference';
    try {
      await updateSecondFactorPreference({ enabled, password: proof.password });
      ElMessage.success(t('system.secondFactor.preferenceSaved'));
      await store.refreshStatus();
    } catch {
      await store.refreshStatus();
    } finally {
      loadingAction.value = null;
    }
  }
</script>

<template>
  <div v-if="status" class="second-factor-panel">
    <el-alert
      v-if="!status.enabled"
      type="info"
      :closable="false"
      show-icon
      :title="t('system.secondFactor.globalDisabledTitle')"
      :description="t('system.secondFactor.globalDisabledDescription')"
    />
    <template v-else>
      <div v-if="status.roleForced" class="factor-card">
        <el-alert type="info" :closable="false" show-icon :title="forcedHint" />
      </div>

      <div class="factor-card">
        <div class="factor-header">
          <div>
            <div class="factor-title">{{ t('system.secondFactor.personalPreference') }}</div>
            <div class="factor-desc">{{ personalPreferenceDesc }}</div>
          </div>
          <el-switch
            :model-value="status.userEnabled"
            :loading="loadingAction === 'preference'"
            :disabled="busy || status.roleForced"
            @change="(value: string | number | boolean) => onTogglePreference(Boolean(value))"
          />
        </div>
      </div>

      <div class="factor-card">
        <div class="factor-header">
          <div>
            <div class="factor-title">{{ t('system.secondFactor.totp') }}</div>
            <div class="factor-desc">
              {{ status.totpEnabled ? t('system.secondFactor.totpEnabledDesc') : totpDisabledDesc }}
            </div>
          </div>
          <div class="factor-actions">
            <el-button
              v-if="!status.totpEnabled"
              type="primary"
              :loading="loadingAction === 'totp-setup'"
              :disabled="busy && loadingAction !== 'totp-setup'"
              @click="startTotpSetup"
            >
              {{ t('system.secondFactor.setupTotp') }}
            </el-button>
            <template v-else>
              <el-button
                :loading="loadingAction === 'totp-view'"
                :disabled="busy && loadingAction !== 'totp-view'"
                @click="viewTotpEnrollment"
              >
                {{ t('system.secondFactor.viewTotp') }}
              </el-button>
              <el-button
                :loading="loadingAction === 'totp-disable'"
                :disabled="busy && loadingAction !== 'totp-disable'"
                @click="onDisableTotp"
              >
                {{ t('system.secondFactor.disableTotp') }}
              </el-button>
            </template>
          </div>
        </div>
      </div>

      <div v-if="status.passkeyEnabled" class="factor-card">
        <div class="factor-header">
          <div>
            <div class="factor-title">{{ t('system.secondFactor.passkey') }}</div>
            <div class="factor-desc">
              {{
                passkeySupported()
                  ? t('system.secondFactor.passkeyDesc')
                  : t('system.secondFactor.passkeyUnsupported')
              }}
            </div>
          </div>
          <el-button
            type="primary"
            :loading="loadingAction === 'passkey-add'"
            :disabled="!passkeyAvailable || (busy && loadingAction !== 'passkey-add')"
            @click="addPasskey"
          >
            {{ t('system.secondFactor.addPasskey') }}
          </el-button>
        </div>
        <div v-if="status.passkeys.length" class="passkey-list">
          <div v-for="item in status.passkeys" :key="item.id" class="passkey-row">
            <span class="passkey-name">{{ item.name }}</span>
            <el-button
              size="small"
              :loading="loadingAction === `passkey-remove:${item.id}`"
              :disabled="busy && loadingAction !== `passkey-remove:${item.id}`"
              @click="onRemovePasskey(item.id)"
            >
              {{ t('system.secondFactor.removePasskey') }}
            </el-button>
          </div>
        </div>
      </div>

      <div class="factor-card">
        <div class="factor-header">
          <div>
            <div class="factor-title">{{ t('system.secondFactor.recoveryCodes') }}</div>
            <div class="factor-desc">
              {{
                hasFactor
                  ? t('system.secondFactor.recoveryRemaining', { count: status.recoveryCodeCount })
                  : t('system.secondFactor.recoveryBindFirst')
              }}
            </div>
          </div>
          <el-button
            :loading="loadingAction === 'recovery'"
            :disabled="!hasFactor || (busy && loadingAction !== 'recovery')"
            @click="onRegenerateRecoveryCodes"
          >
            {{ t('system.secondFactor.regenerateRecoveryCodes') }}
          </el-button>
        </div>
      </div>
    </template>

    <el-dialog
      v-model="totpDialogVisible"
      :title="
        totpDialogMode === 'view'
          ? t('system.secondFactor.viewTotpTitle')
          : t('system.secondFactor.setupTotp')
      "
      width="460px"
    >
      <div v-if="totpSetup" class="totp-dialog">
        <img v-if="totpQr" :src="totpQr" alt="TOTP QR" class="totp-qr" />
        <p class="totp-hint">{{ t('system.secondFactor.totpSetupHint') }}</p>
        <p v-if="totpDialogMode === 'view'" class="totp-hint">
          {{ t('system.secondFactor.totpMultiDeviceHint') }}
        </p>
        <p class="totp-secret-label">{{ t('system.secondFactor.totpManualSecretLabel') }}</p>
        <div class="totp-secret">{{ totpSetup.secret }}</div>
        <el-input
          v-if="totpDialogMode === 'setup'"
          v-model="totpCode"
          maxlength="6"
          :placeholder="t('system.secondFactor.totpPlaceholder')"
          @keyup.enter="submitTotpConfirm"
        />
      </div>
      <template #footer>
        <el-button v-if="totpDialogMode === 'view'" @click="totpDialogVisible = false">
          {{ t('common.close') }}
        </el-button>
        <template v-else>
          <el-button @click="totpDialogVisible = false">{{ t('common.cancel') }}</el-button>
          <el-button
            type="primary"
            :loading="loadingAction === 'totp-confirm'"
            @click="submitTotpConfirm"
          >
            {{ t('common.confirm') }}
          </el-button>
        </template>
      </template>
    </el-dialog>

    <el-dialog
      v-model="recoveryCodesVisible"
      :title="t('system.secondFactor.recoveryCodes')"
      width="560px"
    >
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        :title="t('system.secondFactor.recoverySaveOnce')"
      />
      <div class="recovery-grid">
        <code v-for="code in recoveryCodes" :key="code">{{ code }}</code>
      </div>
      <template #footer>
        <el-button @click="exportRecoveryCodes">
          {{ t('system.secondFactor.exportRecoveryCodes') }}
        </el-button>
        <el-button type="primary" @click="copyRecoveryCodes">
          {{ t('system.secondFactor.copyRecoveryCodes') }}
        </el-button>
        <el-button @click="recoveryCodesVisible = false">{{ t('common.close') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
  .second-factor-panel {
    display: flex;
    flex-direction: column;
    gap: 16px;
    width: 100%;
  }

  .factor-card {
    padding: 16px 20px;
    border: 1px solid var(--app-border);
    border-radius: 8px;
    background: var(--app-bg-card);
  }

  .factor-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 16px;
  }

  .factor-actions {
    display: flex;
    flex-wrap: wrap;
    justify-content: flex-end;
    gap: 8px;
  }

  .factor-title {
    font-weight: 600;
    margin-bottom: 4px;
  }

  .factor-desc {
    font-size: 13px;
    color: var(--app-text-secondary);
  }

  .passkey-list {
    margin-top: 12px;
    display: flex;
    flex-direction: column;
    gap: 8px;
  }

  .passkey-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    padding: 8px 12px;
    border-radius: 6px;
    background: var(--app-bg-hover);
  }

  .totp-dialog {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 12px;
  }

  .totp-qr {
    width: 220px;
    height: 220px;
  }

  .totp-hint {
    margin: 0;
    color: var(--app-text-secondary);
    font-size: 13px;
    line-height: 1.6;
    text-align: center;
  }

  .totp-secret-label {
    margin: 0;
    color: var(--app-text-secondary);
    font-size: 12px;
  }

  .totp-secret {
    font-family: monospace;
    word-break: break-all;
    font-size: 13px;
  }

  .recovery-grid {
    display: grid;
    grid-template-columns: repeat(2, 1fr);
    gap: 8px;
    margin-top: 16px;
  }

  .recovery-grid code {
    padding: 8px;
    border-radius: 4px;
    background: var(--app-bg-hover);
    text-align: center;
    font-size: 14px;
  }
</style>
