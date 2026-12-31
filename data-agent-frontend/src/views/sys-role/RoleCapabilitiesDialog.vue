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
  import { ElMessage, ElMessageBox } from 'element-plus';
  import * as api from '@/api/sysRole';
  import { useI18n } from 'vue-i18n';
  import { usePermissionLabels } from '@/composables/usePermissionLabels';
  const { t } = useI18n();
  const { permissionName, permissionModuleName, presetName, presetDescription } =
    usePermissionLabels();
  const props = defineProps<{ roleId: number | null }>();
  const visible = defineModel<boolean>({ required: true });
  const catalog = ref<api.PermissionDefinition[]>([]);
  const presets = ref<api.PermissionPreset[]>([]);
  const selected = ref<string[]>([]);
  const loading = ref(false);
  const saving = ref(false);
  const displayCatalog = computed(() =>
    catalog.value.map(item => ({
      ...item,
      displayName: permissionName(item.code, item.name),
      displayModule: permissionModuleName(item.code, item.module),
    })),
  );
  const groups = computed(() => [...new Set(displayCatalog.value.map(p => p.displayModule))]);
  watch([visible, () => props.roleId], async ([value, roleId], _previous, onCleanup) => {
    let current = true;
    onCleanup(() => {
      current = false;
    });
    if (!value || roleId == null) return;
    loading.value = true;
    selected.value = [];
    catalog.value = [];
    presets.value = [];
    try {
      const [definitions, presetDefinitions, codes] = await Promise.all([
        api.getPermissionCatalog(),
        api.getPermissionPresets(),
        api.getCapabilities(roleId),
      ]);
      if (!current) return;
      catalog.value = definitions;
      presets.value = presetDefinitions;
      selected.value = codes.filter(code =>
        definitions.some(p => p.code === code && !p.superAdminOnly),
      );
    } finally {
      if (current) loading.value = false;
    }
  });
  function moduleCodes(module: string) {
    return displayCatalog.value
      .filter(item => item.displayModule === module && !item.superAdminOnly)
      .map(item => item.code);
  }

  function isModuleAllSelected(module: string) {
    const codes = moduleCodes(module);
    return codes.length > 0 && codes.every(code => selected.value.includes(code));
  }

  function toggleModule(module: string, checked: boolean) {
    const current = new Set(selected.value);
    moduleCodes(module).forEach(code => {
      if (checked) current.add(code);
      else current.delete(code);
    });
    selected.value = [...current];
  }

  function toggleCode(code: string, checked: boolean) {
    const current = new Set(selected.value);
    if (checked) current.add(code);
    else current.delete(code);
    selected.value = [...current];
  }

  function isPresetApplied(preset: api.PermissionPreset) {
    return preset.codes.length > 0 && preset.codes.every(code => selected.value.includes(code));
  }

  function togglePreset(preset: api.PermissionPreset) {
    const allowed = new Set(
      catalog.value.filter(item => !item.superAdminOnly).map(item => item.code),
    );
    const current = new Set(selected.value);
    const removing = isPresetApplied(preset);
    preset.codes.forEach(code => {
      if (!allowed.has(code)) return;
      if (removing) current.delete(code);
      else current.add(code);
    });
    selected.value = [...current];
  }

  function clearSelection() {
    selected.value = [];
  }

  async function selectAllAssignable() {
    try {
      await ElMessageBox.confirm(
        t('system.capabilities.selectAllConfirm'),
        t('system.capabilities.selectAllTitle'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
    } catch {
      return;
    }
    selected.value = catalog.value.filter(item => !item.superAdminOnly).map(item => item.code);
  }

  async function save() {
    if (props.roleId == null) return;
    saving.value = true;
    try {
      await api.saveCapabilities(props.roleId, selected.value);
      ElMessage.success(t('system.capabilities.saved'));
      visible.value = false;
    } finally {
      saving.value = false;
    }
  }
</script>
<template>
  <el-drawer
    v-model="visible"
    :title="t('system.capabilities.title')"
    size="960px"
    :close-on-click-modal="false"
  >
    <div v-loading="loading">
      <p>{{ t('system.capabilities.description') }}</p>
      <div class="preset-row">
        <template v-if="presets.length > 0">
          <span class="preset-label">{{ t('system.capabilities.presets') }}</span>
          <el-button
            v-for="preset in presets"
            :key="preset.code"
            size="small"
            :disabled="loading"
            :class="{ active: isPresetApplied(preset) }"
            :title="
              t('system.capabilities.presetTitle', {
                description: presetDescription(preset.code, preset.description),
              })
            "
            @click="togglePreset(preset)"
          >
            {{ presetName(preset.code, preset.name) }}
          </el-button>
        </template>
        <div class="selection-actions">
          <el-button
            size="small"
            :disabled="loading || selected.length === 0"
            @click="clearSelection"
          >
            {{ t('system.capabilities.clear') }}
          </el-button>
          <el-button
            size="small"
            :disabled="loading || catalog.length === 0"
            @click="selectAllAssignable"
          >
            {{ t('system.capabilities.selectAll') }}
          </el-button>
        </div>
      </div>
      <section v-for="group in groups" :key="group" class="permission-group">
        <el-checkbox
          :model-value="isModuleAllSelected(group)"
          :disabled="loading"
          @change="(val: boolean) => toggleModule(group, val)"
        >
          <strong>{{ group }}</strong>
        </el-checkbox>
        <br />
        <el-checkbox
          v-for="item in displayCatalog.filter(p => p.displayModule === group)"
          :key="item.code"
          :model-value="selected.includes(item.code)"
          :disabled="item.superAdminOnly"
          :title="item.code"
          @change="(val: boolean) => toggleCode(item.code, val)"
        >
          {{ item.displayName
          }}{{ item.superAdminOnly ? t('system.capabilities.superAdminOnly') : '' }}
        </el-checkbox>
      </section>
    </div>
    <template #footer>
      <el-button @click="visible = false">{{ t('common.cancel') }}</el-button>
      <el-button
        type="primary"
        :disabled="loading || catalog.length === 0"
        :loading="saving"
        @click="save"
      >
        {{ t('common.save') }}
      </el-button>
    </template>
  </el-drawer>
</template>

<style scoped>
  .preset-row {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 6px;
    margin-bottom: 12px;
  }

  .preset-label {
    font-size: 13px;
    color: var(--app-text-muted);
  }

  .preset-row .el-button {
    margin-left: 0;
  }

  .selection-actions {
    display: flex;
    gap: 6px;
    margin-left: auto;
  }

  .preset-row .el-button.active {
    border-color: var(--el-color-primary);
    color: var(--el-color-primary);
    background-color: var(--el-color-primary-light-9);
  }

  .permission-group {
    margin-bottom: 12px;
  }
</style>
