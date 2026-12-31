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
  import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import HelpTip from '@/components/common/HelpTip.vue';
  import {
    createThirdPartyAuthProvider,
    previewThirdPartyAuthCallbackUrl,
    updateThirdPartyAuthProvider,
    type ThirdPartyAuthProvider,
  } from '@/api/thirdPartyAuth';
  import { useI18n } from 'vue-i18n';
  import {
    defaultProviderForm,
    thirdPartyAuthTemplates,
    type ThirdPartyAuthForm,
    type ThirdPartyAuthTemplate,
  } from '../templates';

  const props = defineProps<{
    modelValue: boolean;
    provider: ThirdPartyAuthProvider | null;
  }>();

  const emit = defineEmits<{
    (event: 'update:modelValue', value: boolean): void;
    (event: 'saved'): void;
  }>();

  const { t } = useI18n();
  const formRef = ref<FormInstance>();
  const saving = ref(false);
  const selectedTemplate = ref<ThirdPartyAuthTemplate['key']>('custom');
  const clearClientSecret = ref(false);
  const callbackPreview = ref('');
  const form = reactive<ThirdPartyAuthForm>({ ...defaultProviderForm });
  let callbackPreviewTimer: number | undefined;
  let callbackPreviewRequestId = 0;

  const isEdit = computed(() => props.provider !== null);
  const advancedSections = ref<string[]>([]);
  const displayCallbackUrl = computed(() =>
    isEdit.value ? (props.provider?.callbackUrl ?? '') : callbackPreview.value,
  );

  const rules = computed<FormRules>(() => ({
    code: [
      { required: true, message: t('system.thirdPartyAuth.codeRequired'), trigger: 'blur' },
      {
        pattern: /^[a-z0-9][a-z0-9_-]{0,31}$/,
        message: t('system.thirdPartyAuth.codePattern'),
        trigger: 'blur',
      },
    ],
    displayName: [
      { required: true, message: t('system.thirdPartyAuth.displayNameRequired'), trigger: 'blur' },
    ],
    authorizationUri: [
      { required: true, message: t('system.thirdPartyAuth.urlRequired'), trigger: 'blur' },
    ],
    tokenUri: [
      { required: true, message: t('system.thirdPartyAuth.urlRequired'), trigger: 'blur' },
    ],
    userInfoUri: [
      { required: true, message: t('system.thirdPartyAuth.urlRequired'), trigger: 'blur' },
    ],
    clientId: [
      { required: true, message: t('system.thirdPartyAuth.clientIdRequired'), trigger: 'blur' },
    ],
    clientSecret: [
      {
        validator: (_rule, value, callback) => {
          if (!isEdit.value && !value) {
            callback(new Error(t('system.thirdPartyAuth.clientSecretRequired')));
            return;
          }
          callback();
        },
        trigger: 'blur',
      },
    ],
    subjectFields: [
      {
        required: true,
        message: t('system.thirdPartyAuth.subjectFieldsRequired'),
        trigger: 'blur',
      },
    ],
  }));

  watch(
    () => props.modelValue,
    visible => {
      if (!visible) return;
      initialize();
    },
  );

  watch(
    () => form.code,
    () => {
      if (props.modelValue && !isEdit.value) {
        scheduleCallbackPreview();
      }
    },
  );

  watch(clearClientSecret, value => {
    if (value) {
      form.clientSecret = '';
    }
  });

  onBeforeUnmount(clearCallbackPreviewTimer);

  function initialize() {
    const provider = props.provider;
    selectedTemplate.value = 'custom';
    advancedSections.value = [];
    clearClientSecret.value = false;
    callbackPreview.value = '';
    clearCallbackPreviewTimer();
    callbackPreviewRequestId++;
    if (provider) {
      Object.assign(form, {
        code: provider.code,
        displayName: provider.displayName,
        iconUrl: provider.iconUrl ?? '',
        authorizationUri: provider.authorizationUri,
        tokenUri: provider.tokenUri,
        userInfoUri: provider.userInfoUri,
        clientId: provider.clientId,
        clientSecret: '',
        adapter: provider.adapter || 'STANDARD_OAUTH2',
        scopes: provider.scopes ?? '',
        tokenRequestFormat: provider.tokenRequestFormat,
        tokenAuthMethod: provider.tokenAuthMethod,
        tokenClientIdParam: provider.tokenClientIdParam,
        tokenClientSecretParam: provider.tokenClientSecretParam,
        tokenGrantTypeParam: provider.tokenGrantTypeParam,
        tokenRedirectUriParam: provider.tokenRedirectUriParam,
        tokenAccessTokenField: provider.tokenAccessTokenField,
        userInfoTokenHeader: provider.userInfoTokenHeader,
        userInfoTokenPrefix: provider.userInfoTokenPrefix,
        subjectFields: provider.subjectFields,
        displayNameFields: provider.displayNameFields ?? '',
        description: provider.description ?? '',
      });
    } else {
      Object.assign(form, { ...defaultProviderForm });
      scheduleCallbackPreview();
    }
    formRef.value?.clearValidate();
  }

  function applyTemplate(key: ThirdPartyAuthTemplate['key']) {
    const template = thirdPartyAuthTemplates.find(item => item.key === key);
    if (!template) return;
    const retainedClientId = form.clientId;
    const retainedClientSecret = form.clientSecret;
    Object.assign(form, defaultProviderForm, template.fields, {
      displayName: key === 'custom' ? '' : t(template.labelKey),
      description: key === 'custom' ? '' : t(`system.thirdPartyAuth.templateDescriptions.${key}`),
      clientId: retainedClientId,
      clientSecret: retainedClientSecret,
    });
    formRef.value?.clearValidate();
  }

  function clearCallbackPreviewTimer() {
    if (callbackPreviewTimer !== undefined) {
      window.clearTimeout(callbackPreviewTimer);
      callbackPreviewTimer = undefined;
    }
  }

  function scheduleCallbackPreview() {
    clearCallbackPreviewTimer();
    const code = form.code.trim().toLowerCase();
    if (!code) {
      callbackPreview.value = '';
      return;
    }
    const requestId = ++callbackPreviewRequestId;
    callbackPreviewTimer = window.setTimeout(async () => {
      try {
        const url = await previewThirdPartyAuthCallbackUrl(code);
        if (requestId === callbackPreviewRequestId) {
          callbackPreview.value = url;
        }
      } catch {
        if (requestId === callbackPreviewRequestId) {
          callbackPreview.value = '';
        }
      }
    }, 250);
  }

  async function copyCallback() {
    const value = displayCallbackUrl.value;
    if (!value) return;
    try {
      await navigator.clipboard.writeText(value);
      ElMessage.success(t('system.thirdPartyAuth.callbackCopied'));
    } catch {
      ElMessage.error(t('system.thirdPartyAuth.copyFailed'));
    }
  }

  async function submit() {
    if (!formRef.value || saving.value) return;
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;
    saving.value = true;
    try {
      const payload = {
        ...form,
        code: form.code.trim().toLowerCase(),
        clientSecret: clearClientSecret.value ? '' : (form.clientSecret ?? ''),
        clearClientSecret: clearClientSecret.value || undefined,
      };
      if (props.provider) {
        await updateThirdPartyAuthProvider(props.provider.id, payload);
        ElMessage.success(t('system.thirdPartyAuth.updated'));
      } else {
        await createThirdPartyAuthProvider(payload);
        ElMessage.success(t('system.thirdPartyAuth.created'));
      }
      emit('update:modelValue', false);
      emit('saved');
    } catch {
      // 请求拦截器已提示
    } finally {
      saving.value = false;
    }
  }
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="isEdit ? t('system.thirdPartyAuth.edit') : t('system.thirdPartyAuth.create')"
    width="780px"
    :close-on-click-modal="false"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="190px">
      <el-form-item v-if="!isEdit">
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.template') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.template') }}</HelpTip>
          </span>
        </template>
        <el-select v-model="selectedTemplate" @change="applyTemplate">
          <el-option
            v-for="template in thirdPartyAuthTemplates"
            :key="template.key"
            :label="t(template.labelKey)"
            :value="template.key"
          />
        </el-select>
      </el-form-item>

      <el-form-item prop="code">
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.code') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.code') }}</HelpTip>
          </span>
        </template>
        <el-input
          v-model="form.code"
          :disabled="isEdit"
          :placeholder="t('system.thirdPartyAuth.codePlaceholder')"
          maxlength="32"
        />
      </el-form-item>
      <el-form-item prop="displayName">
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.displayName') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.displayName') }}</HelpTip>
          </span>
        </template>
        <el-input v-model="form.displayName" maxlength="64" />
      </el-form-item>
      <el-form-item>
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.callbackUrl') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.callbackUrl') }}</HelpTip>
          </span>
        </template>
        <el-input
          :model-value="displayCallbackUrl"
          readonly
          :placeholder="isEdit ? '' : t('system.thirdPartyAuth.callbackPreviewPlaceholder')"
        >
          <template #append>
            <el-button :disabled="!displayCallbackUrl" @click="copyCallback">
              {{ t('common.copy') }}
            </el-button>
          </template>
        </el-input>
      </el-form-item>
      <el-form-item prop="clientId">
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.clientId') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.clientId') }}</HelpTip>
          </span>
        </template>
        <el-input v-model="form.clientId" maxlength="255" />
      </el-form-item>
      <el-form-item prop="clientSecret">
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.clientSecret') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.clientSecret') }}</HelpTip>
          </span>
        </template>
        <el-input
          v-model="form.clientSecret"
          type="password"
          show-password
          maxlength="500"
          :disabled="clearClientSecret"
          :placeholder="
            isEdit && provider?.clientSecretConfigured
              ? t('system.thirdPartyAuth.secretKeepHint')
              : t('system.thirdPartyAuth.secretPlaceholder')
          "
        />
        <el-checkbox
          v-if="isEdit && provider?.clientSecretConfigured"
          v-model="clearClientSecret"
          class="secret-clear-checkbox"
        >
          {{ t('system.thirdPartyAuth.clearClientSecret') }}
        </el-checkbox>
      </el-form-item>
      <el-form-item prop="iconUrl">
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.iconUrl') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.iconUrl') }}</HelpTip>
          </span>
        </template>
        <el-input
          v-model="form.iconUrl"
          maxlength="512"
          :placeholder="t('system.thirdPartyAuth.iconUrlPlaceholder')"
        >
          <template #prefix>
            <img v-if="form.iconUrl" :src="form.iconUrl" alt="" class="icon-preview" />
          </template>
        </el-input>
      </el-form-item>
      <el-form-item prop="authorizationUri">
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.authorizationUri') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.authorizationUri') }}</HelpTip>
          </span>
        </template>
        <el-input v-model="form.authorizationUri" maxlength="1000" />
      </el-form-item>
      <el-form-item prop="tokenUri">
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.tokenUri') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.tokenUri') }}</HelpTip>
          </span>
        </template>
        <el-input v-model="form.tokenUri" maxlength="1000" />
      </el-form-item>
      <el-form-item prop="userInfoUri">
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.userInfoUri') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.userInfoUri') }}</HelpTip>
          </span>
        </template>
        <el-input v-model="form.userInfoUri" maxlength="1000" />
      </el-form-item>
      <el-form-item>
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.scopes') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.scopes') }}</HelpTip>
          </span>
        </template>
        <el-input v-model="form.scopes" maxlength="1000" />
      </el-form-item>
      <el-form-item prop="subjectFields">
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.subjectFields') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.subjectFields') }}</HelpTip>
          </span>
        </template>
        <el-input
          v-model="form.subjectFields"
          maxlength="500"
          :placeholder="t('system.thirdPartyAuth.subjectFieldsPlaceholder')"
        />
      </el-form-item>
      <el-form-item>
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.displayNameFields') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.displayNameFields') }}</HelpTip>
          </span>
        </template>
        <el-input v-model="form.displayNameFields" maxlength="500" />
      </el-form-item>

      <el-collapse v-model="advancedSections">
        <el-collapse-item name="advanced" :title="t('system.thirdPartyAuth.advanced')">
          <el-form-item>
            <template #label>
              <span class="form-label">
                {{ t('system.thirdPartyAuth.tokenRequestFormat') }}
                <HelpTip>{{ t('system.thirdPartyAuth.help.tokenRequestFormat') }}</HelpTip>
              </span>
            </template>
            <el-select v-model="form.tokenRequestFormat">
              <el-option label="FORM" value="FORM" />
              <el-option label="JSON" value="JSON" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <template #label>
              <span class="form-label">
                {{ t('system.thirdPartyAuth.tokenAuthMethod') }}
                <HelpTip>{{ t('system.thirdPartyAuth.help.tokenAuthMethod') }}</HelpTip>
              </span>
            </template>
            <el-select v-model="form.tokenAuthMethod">
              <el-option label="CLIENT_SECRET_POST" value="CLIENT_SECRET_POST" />
              <el-option label="CLIENT_SECRET_BASIC" value="CLIENT_SECRET_BASIC" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <template #label>
              <span class="form-label">
                {{ t('system.thirdPartyAuth.tokenClientIdParam') }}
                <HelpTip>{{ t('system.thirdPartyAuth.help.tokenClientIdParam') }}</HelpTip>
              </span>
            </template>
            <el-input v-model="form.tokenClientIdParam" maxlength="64" />
          </el-form-item>
          <el-form-item>
            <template #label>
              <span class="form-label">
                {{ t('system.thirdPartyAuth.tokenClientSecretParam') }}
                <HelpTip>{{ t('system.thirdPartyAuth.help.tokenClientSecretParam') }}</HelpTip>
              </span>
            </template>
            <el-input v-model="form.tokenClientSecretParam" maxlength="64" />
          </el-form-item>
          <el-form-item>
            <template #label>
              <span class="form-label">
                {{ t('system.thirdPartyAuth.tokenGrantTypeParam') }}
                <HelpTip>{{ t('system.thirdPartyAuth.help.tokenGrantTypeParam') }}</HelpTip>
              </span>
            </template>
            <el-input v-model="form.tokenGrantTypeParam" maxlength="64" />
          </el-form-item>
          <el-form-item>
            <template #label>
              <span class="form-label">
                {{ t('system.thirdPartyAuth.tokenRedirectUriParam') }}
                <HelpTip>{{ t('system.thirdPartyAuth.help.tokenRedirectUriParam') }}</HelpTip>
              </span>
            </template>
            <el-input v-model="form.tokenRedirectUriParam" maxlength="64" />
          </el-form-item>
          <el-form-item>
            <template #label>
              <span class="form-label">
                {{ t('system.thirdPartyAuth.tokenAccessTokenField') }}
                <HelpTip>{{ t('system.thirdPartyAuth.help.tokenAccessTokenField') }}</HelpTip>
              </span>
            </template>
            <el-input v-model="form.tokenAccessTokenField" maxlength="255" />
          </el-form-item>
          <el-form-item>
            <template #label>
              <span class="form-label">
                {{ t('system.thirdPartyAuth.userInfoTokenHeader') }}
                <HelpTip>{{ t('system.thirdPartyAuth.help.userInfoTokenHeader') }}</HelpTip>
              </span>
            </template>
            <el-input v-model="form.userInfoTokenHeader" maxlength="128" />
          </el-form-item>
          <el-form-item>
            <template #label>
              <span class="form-label">
                {{ t('system.thirdPartyAuth.userInfoTokenPrefix') }}
                <HelpTip>{{ t('system.thirdPartyAuth.help.userInfoTokenPrefix') }}</HelpTip>
              </span>
            </template>
            <el-input v-model="form.userInfoTokenPrefix" maxlength="32" />
          </el-form-item>
        </el-collapse-item>
      </el-collapse>

      <el-form-item>
        <template #label>
          <span class="form-label">
            {{ t('system.thirdPartyAuth.description') }}
            <HelpTip>{{ t('system.thirdPartyAuth.help.description') }}</HelpTip>
          </span>
        </template>
        <el-input v-model="form.description" type="textarea" :rows="2" maxlength="500" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="emit('update:modelValue', false)">{{ t('common.cancel') }}</el-button>
      <el-button type="primary" :loading="saving" @click="submit">
        {{ t('common.confirm') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
  .icon-preview {
    width: 18px;
    height: 18px;
    border-radius: 4px;
    object-fit: contain;
  }

  .secret-clear-checkbox {
    display: flex;
    margin-top: 6px;
  }

  .form-label {
    display: inline-flex;
    align-items: center;
    gap: 4px;
  }

  .hint-text {
    color: var(--app-text-muted);
    font-size: 13px;
  }
</style>
