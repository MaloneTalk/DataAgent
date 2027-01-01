/*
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
 */

import { defineStore } from 'pinia';
import { ref } from 'vue';
import { fetchSecondFactorStatus, type SecondFactorStatus } from '@/api/secondFactor';

let pendingResolver: ((verified: boolean) => void) | null = null;
let pendingPromise: Promise<boolean> | null = null;

export const useSecondFactorStore = defineStore('secondFactor', () => {
  const status = ref<SecondFactorStatus | null>(null);
  const stepUpToken = ref<string | null>(null);
  const stepUpExpiresAt = ref<number>(0);
  const dialogVisible = ref(false);
  const dialogAllowsRecovery = ref(false);
  const setupPromptVisible = ref(false);
  const setupPromptDismissed = ref(false);

  async function refreshStatus() {
    try {
      status.value = await fetchSecondFactorStatus();
      const setupRequired = Boolean(status.value?.setupRequired);
      if (!setupRequired) {
        setupPromptVisible.value = false;
        setupPromptDismissed.value = false;
      } else if (!setupPromptDismissed.value) {
        setupPromptVisible.value = true;
      }
    } catch {
      // 未登录或会话失效由认证流程处理。
    }
    return status.value;
  }

  function setStepUpToken(token: string, expiresAt?: string) {
    stepUpToken.value = token;
    const parsedExpiry = expiresAt ? Date.parse(expiresAt) : NaN;
    stepUpExpiresAt.value = Number.isFinite(parsedExpiry) ? parsedExpiry : 0;
  }

  function getStepUpToken(): string | null {
    if (!stepUpToken.value) return null;
    if (stepUpExpiresAt.value > 0 && stepUpExpiresAt.value <= Date.now()) {
      clearStepUpToken();
      return null;
    }
    return stepUpToken.value;
  }

  function clearStepUpToken() {
    stepUpToken.value = null;
    stepUpExpiresAt.value = 0;
  }

  function notifySetupRequired() {
    setupPromptDismissed.value = false;
    setupPromptVisible.value = true;
  }

  function dismissSetupPrompt() {
    setupPromptVisible.value = false;
    setupPromptDismissed.value = true;
  }

  function resetSetupPromptState() {
    setupPromptVisible.value = false;
    setupPromptDismissed.value = false;
  }

  function promptStepUp(options?: { allowRecovery?: boolean }): Promise<boolean> {
    if (pendingPromise) return pendingPromise;
    dialogAllowsRecovery.value = Boolean(options?.allowRecovery);
    dialogVisible.value = true;
    pendingPromise = new Promise<boolean>(resolve => {
      pendingResolver = resolve;
    });
    return pendingPromise;
  }

  function completeStepUp(verified: boolean) {
    dialogVisible.value = false;
    const resolver = pendingResolver;
    pendingResolver = null;
    pendingPromise = null;
    resolver?.(verified);
  }

  return {
    status,
    stepUpToken,
    dialogVisible,
    dialogAllowsRecovery,
    setupPromptVisible,
    refreshStatus,
    setStepUpToken,
    getStepUpToken,
    clearStepUpToken,
    notifySetupRequired,
    dismissSetupPrompt,
    resetSetupPromptState,
    promptStepUp,
    completeStepUp,
  };
});
