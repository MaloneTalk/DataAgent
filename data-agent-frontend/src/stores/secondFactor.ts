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
  const dialogVisible = ref(false);
  const setupPromptVisible = ref(false);

  async function refreshStatus() {
    try {
      status.value = await fetchSecondFactorStatus();
      setupPromptVisible.value = Boolean(status.value?.setupRequired);
    } catch {
      // 未登录或会话失效由认证流程处理。
    }
    return status.value;
  }

  function setStepUpToken(token: string) {
    stepUpToken.value = token;
  }

  function getStepUpToken(): string | null {
    return stepUpToken.value;
  }

  function clearStepUpToken() {
    stepUpToken.value = null;
  }

  function notifySetupRequired() {
    setupPromptVisible.value = true;
  }

  function dismissSetupPrompt() {
    setupPromptVisible.value = false;
  }

  function promptStepUp(): Promise<boolean> {
    if (pendingPromise) return pendingPromise;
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
    setupPromptVisible,
    refreshStatus,
    setStepUpToken,
    getStepUpToken,
    clearStepUpToken,
    notifySetupRequired,
    dismissSetupPrompt,
    promptStepUp,
    completeStepUp,
  };
});
