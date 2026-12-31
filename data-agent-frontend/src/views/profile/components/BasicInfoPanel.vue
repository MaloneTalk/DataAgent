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
 -->

<script setup lang="ts">
  import { computed, reactive, ref } from 'vue';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import { updateProfile } from '@/api/auth';
  import { usePermissionLabels } from '@/composables/usePermissionLabels';
  import { useUserStore } from '@/stores/user';
  import { formatDateTime } from '@/utils/dateTime';
  import { useI18n } from 'vue-i18n';

  const { t } = useI18n();
  const userStore = useUserStore();
  const { permissionName, permissionModuleName } = usePermissionLabels();

  const info = computed(() => userStore.userInfo);
  const displayNameDialogVisible = ref(false);
  const saveLoading = ref(false);
  const formRef = ref<FormInstance>();
  const form = reactive({ displayName: '' });

  const rules = computed<FormRules<typeof form>>(() => ({
    displayName: [
      {
        required: true,
        message: t('layout.profile.basic.displayNameRequired'),
        trigger: 'blur',
      },
    ],
  }));

  const capabilityGroups = computed(() => {
    const codes = info.value?.permissions ?? [];
    const groups = new Map<string, { title: string; items: { code: string; name: string }[] }>();
    codes.forEach(code => {
      const title = permissionModuleName(code, code);
      const group = groups.get(title) ?? { title, items: [] };
      group.items.push({ code, name: permissionName(code, code) });
      groups.set(title, group);
    });
    return Array.from(groups.values()).sort((left, right) =>
      left.title.localeCompare(right.title, 'zh-CN'),
    );
  });

  function openEditDisplayName() {
    form.displayName = info.value?.displayName ?? '';
    formRef.value?.clearValidate();
    displayNameDialogVisible.value = true;
  }

  async function saveDisplayName() {
    if (!formRef.value || saveLoading.value) return;
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;
    saveLoading.value = true;
    try {
      const updated = await updateProfile({ displayName: form.displayName.trim() });
      userStore.setUserInfo(updated);
      displayNameDialogVisible.value = false;
      ElMessage.success(t('layout.profile.basic.saveSuccess'));
    } catch {
      // 请求层统一提示
    } finally {
      saveLoading.value = false;
    }
  }
</script>

<template>
  <div v-if="info" class="profile-section">
    <el-descriptions :column="2" border>
      <el-descriptions-item :label="t('layout.profile.basic.username')">
        {{ info.username }}
      </el-descriptions-item>
      <el-descriptions-item :label="t('layout.profile.basic.displayName')">
        <div class="inline-value">
          <span>{{ info.displayName }}</span>
          <el-button type="primary" link @click="openEditDisplayName">
            {{ t('layout.profile.basic.editDisplayName') }}
          </el-button>
        </div>
      </el-descriptions-item>
      <el-descriptions-item :label="t('layout.profile.basic.role')">
        <el-tag v-if="info.superAdmin" type="danger" size="small">
          {{ t('system.user.superAdmin') }}
        </el-tag>
        <el-tag v-else type="info" size="small">
          {{ info.roleName || t('system.user.unassigned') }}
        </el-tag>
      </el-descriptions-item>
      <el-descriptions-item :label="t('layout.profile.basic.localLogin')">
        <el-tag :type="info.localLoginEnabled ? 'success' : 'info'" size="small">
          {{
            info.localLoginEnabled
              ? t('layout.profile.basic.localLoginEnabled')
              : t('layout.profile.basic.localLoginDisabled')
          }}
        </el-tag>
      </el-descriptions-item>
      <el-descriptions-item :label="t('layout.profile.basic.createTime')">
        {{ formatDateTime(info.createTime) }}
      </el-descriptions-item>
    </el-descriptions>

    <div class="capabilities-section">
      <div class="section-title">
        {{ t('layout.profile.basic.capabilities') }}
      </div>
      <el-alert
        v-if="capabilityGroups.length === 0"
        type="info"
        :closable="false"
        show-icon
        :title="t('layout.profile.basic.capabilitiesEmpty')"
      />
      <div v-else class="capability-groups">
        <div v-for="group in capabilityGroups" :key="group.title" class="capability-group">
          <div class="capability-group-title">{{ group.title }}</div>
          <div class="capability-tags">
            <el-tag v-for="item in group.items" :key="item.code" size="small" type="info">
              {{ item.name }}
            </el-tag>
          </div>
        </div>
      </div>
    </div>

    <el-dialog
      v-model="displayNameDialogVisible"
      :title="t('layout.profile.basic.editDisplayName')"
      width="420px"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item :label="t('layout.profile.basic.displayName')" prop="displayName">
          <el-input
            v-model="form.displayName"
            :placeholder="t('layout.profile.basic.displayNamePlaceholder')"
            maxlength="64"
            @keyup.enter="saveDisplayName"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="displayNameDialogVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="saveLoading" @click="saveDisplayName">
          {{ t('common.save') }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
  .profile-section {
    display: flex;
    flex-direction: column;
    gap: 24px;
  }

  .inline-value {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  .capabilities-section {
    display: flex;
    flex-direction: column;
    gap: 12px;
  }

  .section-title {
    font-size: 14px;
    font-weight: 600;
    color: var(--app-text-primary);
  }

  .capability-groups {
    display: flex;
    flex-direction: column;
    gap: 14px;
  }

  .capability-group {
    display: flex;
    flex-direction: column;
    gap: 8px;
  }

  .capability-group-title {
    font-size: 13px;
    color: var(--app-text-secondary);
  }

  .capability-tags {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
  }
</style>
