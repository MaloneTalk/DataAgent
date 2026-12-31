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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { test } from 'node:test';
import { setImmediate } from 'node:timers/promises';
import { URL } from 'node:url';
import vm from 'node:vm';
import ts from 'typescript';
import { effectScope, nextTick, reactive, ref } from 'vue';

const require = createRequire(import.meta.url);
const i18nMock = { useI18n: () => ({ t: key => key }) };
const source = readFileSync(
  new URL('../src/views/sys-role/RoleDataScopeDialog.vue', import.meta.url),
  'utf8',
);
const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1];
const code = ts.transpileModule(
  `${script}\nmodule.exports = { permVisible, selectedDs, checkedTables, canSave, savePerm };`,
  { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } },
).outputText;

async function settle() {
  await nextTick();
  await setImmediate();
  await nextTick();
}

function dialog(t, overrides = {}) {
  const saved = [];
  const props = reactive({ roleId: 2, roleName: 'Analyst' });
  const api = {
    getDataScope: async () => ({
      datasourceId: 1,
      tableNames: ['orders'],
      hiddenColumns: { orders: ['secret'] },
      rowPolicies: { orders: { mode: 'ALL', conditions: [] } },
      columnTypes: { orders: { id: 'INTEGER', secret: 'TEXT' } },
      scopeVersion: 'v1',
    }),
    getDatasourceObjects: async () => [{ tableName: 'orders', objectType: 'TABLE' }],
    saveDataScope: async (roleId, request) => saved.push({ roleId, request }),
    ...overrides,
  };
  const modules = {
    vue: require('vue'),
    'element-plus': { ElMessage: { success() {} } },
    '@/api/sysRole': api,
    'vue-i18n': i18nMock,
    '@/composables/useDatasourceSelection': {
      useDatasourceSelection: () => ({
        list: ref([]),
        selectedDatasourceId: ref(),
        fetchList: async () => {},
      }),
    },
    '@/api/datasource': {
      getDatasourceList: async () => [{ id: 1, name: 'Source' }],
      getDatasourceObjects: api.getDatasourceObjects,
    },
  };
  const module = { exports: {} };
  const scope = effectScope();
  t.after(() => scope.stop());
  scope.run(() =>
    vm.runInNewContext(code, {
      module,
      exports: module.exports,
      require: name => modules[name],
      defineModel: () => ref(false),
      defineProps: () => props,
    }),
  );
  return { ...module.exports, saved, props };
}

async function open(state) {
  state.permVisible.value = true;
  await settle();
  state.selectedDs.value = 1;
  await settle();
}

function userEditor(t, permissions, component, bindings) {
  const source = readFileSync(
    new URL(`../src/views/sys-user/components/${component}.vue`, import.meta.url),
    'utf8',
  );
  const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1];
  const code = ts.transpileModule(`${script}\nmodule.exports = { ${bindings} };`, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 },
  }).outputText;
  const calls = [];
  const modules = {
    vue: { ...require('vue'), onMounted() {} },
    'element-plus': { ElMessage: { success() {} } },
    'vue-i18n': i18nMock,
    '@/api/sysUser': {
      updateUser: async id => calls.push(['update', id]),
      assignRole: async (id, roleId) => calls.push(['assign', id, roleId]),
      listUsers: async () => ({ items: [], total: 0 }),
    },
    '@/api/sysRole': {},
    '@/stores/user': {
      useUserStore: () => ({ hasPermission: code => permissions.includes(code) }),
    },
    '@/utils/dateTime': {},
  };
  const module = { exports: {} };
  const scope = effectScope();
  t.after(() => scope.stop());
  scope.run(() =>
    vm.runInNewContext(code, {
      module,
      exports: module.exports,
      require: name => modules[name],
      defineProps: () => ({ roleOptions: [] }),
      defineEmits: () => () => {},
      defineExpose() {},
    }),
  );
  return { ...module.exports, calls };
}

test('ordinary users with assignment permission can assign without profile update permission', async t => {
  const state = userEditor(
    t,
    ['sys:user:assign-role'],
    'UserRoleDialog',
    'roleUser, assignedRoleId, onAssignRole',
  );
  state.roleUser.value = { id: 9, roleId: 0 };
  state.assignedRoleId.value = 8;
  await state.onAssignRole();
  assert.deepEqual(state.calls, [['assign', 9, 8]]);
});

test('profile update permission allows saving user details', async t => {
  const state = userEditor(
    t,
    ['sys:user:update'],
    'UserFormDialog',
    'formRef, editingId, onSubmitForm',
  );
  state.formRef.value = { validate: async () => true };
  state.editingId.value = 9;
  await state.onSubmitForm();
  assert.deepEqual(state.calls, [['update', 9]]);
});

for (const method of ['getDataScope', 'getDatasourceObjects', 'columnTypes']) {
  test(`blocks saves when ${method} fails`, async t => {
    const state = dialog(
      t,
      method === 'columnTypes'
        ? {
            getDataScope: async () => ({ datasourceId: 1, tableNames: [], scopeVersion: 'v1' }),
          }
        : {
            [method]: async () => {
              throw new Error('Load failed');
            },
          },
    );
    await open(state);
    assert.equal(state.canSave.value, false);
    await state.savePerm();
    assert.equal(state.saved.length, 0);
  });
}

test('allows an explicit empty grant only after successful loading', async t => {
  const state = dialog(t);
  await open(state);
  assert.equal(state.canSave.value, true);
  state.checkedTables.value = [];
  await state.savePerm();
  assert.equal(state.saved.length, 1);
  assert.equal(state.saved[0].roleId, 2);
  assert.equal(
    JSON.stringify(state.saved[0].request),
    JSON.stringify({
      datasourceId: 1,
      tableNames: [],
      hiddenColumns: {},
      rowPolicies: {},
      scopeVersion: 'v1',
    }),
  );
});

test('blocks stale grants immediately after the role or datasource changes', async t => {
  const state = dialog(t);
  await open(state);
  state.props.roleId = 3;
  assert.equal(state.canSave.value, false);
  await state.savePerm();
  assert.equal(state.saved.length, 0);
  await settle();
  assert.equal(state.canSave.value, true);
  state.selectedDs.value = 2;
  assert.equal(state.canSave.value, false);
  await state.savePerm();
  assert.equal(state.saved.length, 0);
});

test('ignores a late response after a failed switch to another datasource', async t => {
  let finish;
  let calls = 0;
  const state = dialog(t, {
    getDataScope: () => {
      if (calls++ === 0)
        return new Promise(resolve => {
          finish = resolve;
        });
      return Promise.reject(new Error('Load failed'));
    },
  });
  await open(state);
  state.selectedDs.value = 2;
  await settle();
  finish({
    datasourceId: 1,
    tableNames: ['orders'],
    hiddenColumns: { orders: [] },
    rowPolicies: { orders: { mode: 'ALL', conditions: [] } },
    columnTypes: { orders: { id: 'INTEGER' } },
    scopeVersion: 'v1',
  });
  await settle();
  assert.equal(state.canSave.value, false);
  await state.savePerm();
  assert.equal(state.saved.length, 0);
});
