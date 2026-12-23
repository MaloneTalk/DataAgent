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
  import { computed, reactive, ref, watch } from 'vue';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import {
    createThirdPartyAuthProvider,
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
  const form = reactive<ThirdPartyAuthForm>({ ...defaultProviderForm });

  const isEdit = computed(() => props.provider !== null);
  const advancedSections = ref<string[]>([]);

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

  function initialize() {
    const provider = props.provider;
    selectedTemplate.value = 'custom';
    advancedSections.value = [];
    if (provider) {
      Object.assign(form, {
        code: provider.code,
        displayName: provider.displayName,
        authorizationUri: provider.authorizationUri,
        tokenUri: provider.tokenUri,
        userInfoUri: provider.userInfoUri,
        clientId: provider.clientId,
        clientSecret: '',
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

  async function copyCallback() {
    const value = props.provider?.callbackUrl ?? '';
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
        clientSecret: form.clientSecret ?? '',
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
    <el-form ref="formRef" :model="form" :rules="rules" label-width="170px">
      <el-form-item v-if="!isEdit" :label="t('system.thirdPartyAuth.template')">
        <el-select v-model="selectedTemplate" @change="applyTemplate">
          <el-option
            v-for="template in thirdPartyAuthTemplates"
            :key="template.key"
            :label="t(template.labelKey)"
            :value="template.key"
          />
        </el-select>
      </el-form-item>

      <el-form-item :label="t('system.thirdPartyAuth.code')" prop="code">
        <el-input
          v-model="form.code"
          :disabled="isEdit"
          :placeholder="t('system.thirdPartyAuth.codePlaceholder')"
          maxlength="32"
        />
      </el-form-item>
      <el-form-item :label="t('system.thirdPartyAuth.displayName')" prop="displayName">
        <el-input v-model="form.displayName" maxlength="64" />
      </el-form-item>
      <el-form-item :label="t('system.thirdPartyAuth.callbackUrl')">
        <template v-if="isEdit">
          <el-input :model-value="provider?.callbackUrl" readonly>
            <template #append>
              <el-button @click="copyCallback">
                {{ t('common.copy') }}
              </el-button>
            </template>
          </el-input>
        </template>
        <span v-else class="hint-text">{{ t('system.thirdPartyAuth.callbackHint') }}</span>
      </el-form-item>
      <el-form-item :label="t('system.thirdPartyAuth.clientId')" prop="clientId">
        <el-input v-model="form.clientId" maxlength="255" />
      </el-form-item>
      <el-form-item :label="t('system.thirdPartyAuth.clientSecret')" prop="clientSecret">
        <el-input
          v-model="form.clientSecret"
          type="password"
          show-password
          maxlength="500"
          :placeholder="
            isEdit && provider?.clientSecretConfigured
              ? t('system.thirdPartyAuth.secretKeepHint')
              : t('system.thirdPartyAuth.secretPlaceholder')
          "
        />
      </el-form-item>
      <el-form-item :label="t('system.thirdPartyAuth.authorizationUri')" prop="authorizationUri">
        <el-input v-model="form.authorizationUri" maxlength="1000" />
      </el-form-item>
      <el-form-item :label="t('system.thirdPartyAuth.tokenUri')" prop="tokenUri">
        <el-input v-model="form.tokenUri" maxlength="1000" />
      </el-form-item>
      <el-form-item :label="t('system.thirdPartyAuth.userInfoUri')" prop="userInfoUri">
        <el-input v-model="form.userInfoUri" maxlength="1000" />
      </el-form-item>
      <el-form-item :label="t('system.thirdPartyAuth.scopes')">
        <el-input v-model="form.scopes" maxlength="1000" />
      </el-form-item>
      <el-form-item :label="t('system.thirdPartyAuth.subjectFields')" prop="subjectFields">
        <el-input
          v-model="form.subjectFields"
          maxlength="500"
          :placeholder="t('system.thirdPartyAuth.subjectFieldsPlaceholder')"
        />
      </el-form-item>
      <el-form-item :label="t('system.thirdPartyAuth.displayNameFields')">
        <el-input v-model="form.displayNameFields" maxlength="500" />
      </el-form-item>

      <el-collapse v-model="advancedSections">
        <el-collapse-item name="advanced" :title="t('system.thirdPartyAuth.advanced')">
          <el-form-item :label="t('system.thirdPartyAuth.tokenRequestFormat')">
            <el-select v-model="form.tokenRequestFormat">
              <el-option label="FORM" value="FORM" />
              <el-option label="JSON" value="JSON" />
            </el-select>
          </el-form-item>
          <el-form-item :label="t('system.thirdPartyAuth.tokenAuthMethod')">
            <el-select v-model="form.tokenAuthMethod">
              <el-option label="CLIENT_SECRET_POST" value="CLIENT_SECRET_POST" />
              <el-option label="CLIENT_SECRET_BASIC" value="CLIENT_SECRET_BASIC" />
            </el-select>
          </el-form-item>
          <el-form-item :label="t('system.thirdPartyAuth.tokenClientIdParam')">
            <el-input v-model="form.tokenClientIdParam" maxlength="64" />
          </el-form-item>
          <el-form-item :label="t('system.thirdPartyAuth.tokenClientSecretParam')">
            <el-input v-model="form.tokenClientSecretParam" maxlength="64" />
          </el-form-item>
          <el-form-item :label="t('system.thirdPartyAuth.tokenGrantTypeParam')">
            <el-input v-model="form.tokenGrantTypeParam" maxlength="64" />
          </el-form-item>
          <el-form-item :label="t('system.thirdPartyAuth.tokenRedirectUriParam')">
            <el-input v-model="form.tokenRedirectUriParam" maxlength="64" />
          </el-form-item>
          <el-form-item :label="t('system.thirdPartyAuth.tokenAccessTokenField')">
            <el-input v-model="form.tokenAccessTokenField" maxlength="255" />
          </el-form-item>
          <el-form-item :label="t('system.thirdPartyAuth.userInfoTokenHeader')">
            <el-input v-model="form.userInfoTokenHeader" maxlength="128" />
          </el-form-item>
          <el-form-item :label="t('system.thirdPartyAuth.userInfoTokenPrefix')">
            <el-input v-model="form.userInfoTokenPrefix" maxlength="32" />
          </el-form-item>
        </el-collapse-item>
      </el-collapse>

      <el-form-item :label="t('system.thirdPartyAuth.description')">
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
  .hint-text {
    color: var(--app-text-muted);
    font-size: 13px;
  }
</style>
