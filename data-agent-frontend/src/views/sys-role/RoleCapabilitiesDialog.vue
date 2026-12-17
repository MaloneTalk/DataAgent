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
  import { computed, ref, watch } from 'vue';
  import { ElMessage, ElMessageBox } from 'element-plus';
  import * as api from '@/api/sysRole';
  const props = defineProps<{ roleId: number | null }>();
  const visible = defineModel<boolean>({ required: true });
  const catalog = ref<api.PermissionDefinition[]>([]);
  const presets = ref<api.PermissionPreset[]>([]);
  const selected = ref<string[]>([]);
  const loading = ref(false);
  const saving = ref(false);
  const groups = computed(() => [...new Set(catalog.value.map(p => p.module))]);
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
    return catalog.value
      .filter(item => item.module === module && !item.superAdminOnly)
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
        '将勾选所有可分配的功能权限，该角色权限将接近管理员，是否继续？',
        '全选权限',
        { type: 'warning' },
      );
    } catch {
      return;
    }
    selected.value = catalog.value
      .filter(item => !item.superAdminOnly)
      .map(item => item.code);
  }

  async function save() {
    if (props.roleId == null) return;
    saving.value = true;
    try {
      await api.saveCapabilities(props.roleId, selected.value);
      ElMessage.success('功能权限已保存');
      visible.value = false;
    } finally {
      saving.value = false;
    }
  }
</script>
<template>
  <el-drawer v-model="visible" title="角色功能权限" size="960px" :close-on-click-modal="false">
    <div v-loading="loading">
      <p>未勾选的能力默认拒绝。仅授权管理限超级管理员，其余能力可按需分配。</p>
      <div class="preset-row">
        <template v-if="presets.length > 0">
          <span class="preset-label">常用组合：</span>
          <el-button
            v-for="preset in presets"
            :key="preset.code"
            size="small"
            :disabled="loading"
            :class="{ active: isPresetApplied(preset) }"
            :title="`${preset.description}；再次点击取消应用`"
            @click="togglePreset(preset)"
          >
            {{ preset.name }}
          </el-button>
        </template>
        <div class="selection-actions">
          <el-button
            size="small"
            :disabled="loading || selected.length === 0"
            @click="clearSelection"
          >
            清空已选
          </el-button>
          <el-button
            size="small"
            :disabled="loading || catalog.length === 0"
            @click="selectAllAssignable"
          >
            全选可分配项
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
          v-for="item in catalog.filter(p => p.module === group)"
          :key="item.code"
          :model-value="selected.includes(item.code)"
          :disabled="item.superAdminOnly"
          :title="item.code"
          @change="(val: boolean) => toggleCode(item.code, val)"
        >
          {{ item.name }}{{ item.superAdminOnly ? '（仅超管）' : '' }}
        </el-checkbox>
      </section>
    </div>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button
        type="primary"
        :disabled="loading || catalog.length === 0"
        :loading="saving"
        @click="save"
      >
        保存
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
