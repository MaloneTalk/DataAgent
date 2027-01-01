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
const source = readFileSync(
  new URL('../src/views/sys-role/RoleCapabilityLogDrawer.vue', import.meta.url),
  'utf8',
);
const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1];
const code = ts.transpileModule(
  `${script}\nmodule.exports = { visible, logs, total, loading, load };`,
  { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } },
).outputText;

async function settle() {
  await nextTick();
  await setImmediate();
}

function drawer(t) {
  const props = reactive({ roleId: 1, roleName: 'A' });
  const requests = [];
  const module = { exports: {} };
  const scope = effectScope();
  t.after(() => scope.stop());
  const modules = {
    vue: require('vue'),
    'vue-i18n': { useI18n: () => ({ t: key => key }) },
    '@/composables/usePermissionLabels': {
      usePermissionLabels: () => ({ permissionName: (code, fallback) => fallback ?? code }),
    },
    '@/api/sysRole': {
      getCapabilityLogs: () => new Promise((resolve, reject) => requests.push({ resolve, reject })),
      getPermissionCatalog: async () => [{ code: 'sys:role:read', name: 'Read' }],
    },
    '@/utils/dateTime': { formatDateTime: value => value },
  };
  scope.run(() =>
    vm.runInNewContext(code, {
      module,
      exports: module.exports,
      require: name => modules[name],
      defineModel: () => ref(false),
      defineProps: () => props,
    }),
  );
  return { ...module.exports, props, requests };
}

test('an old role response cannot overwrite the current role or stop its loading', async t => {
  const state = drawer(t);
  state.visible.value = true;
  await settle();
  state.props.roleId = 2;
  await settle();
  state.requests[0].resolve({ items: [{ id: 'A' }], total: 1 });
  await settle();
  assert.equal(state.logs.value.length, 0);
  assert.equal(state.loading.value, true);
  state.requests[1].resolve({ items: [{ id: 'B' }], total: 1 });
  await settle();
  assert.equal(state.logs.value[0].id, 'B');
  assert.equal(state.loading.value, false);
});

test('a failed request for another role does not leave the previous role logs', async t => {
  const state = drawer(t);
  state.visible.value = true;
  await settle();
  state.requests[0].resolve({ items: [{ id: 'A' }], total: 1 });
  await settle();
  state.props.roleId = 2;
  await settle();
  state.requests[1].reject(new Error('Request failed'));
  await settle();
  assert.equal(state.logs.value.length, 0);
  assert.equal(state.total.value, 0);
  assert.equal(state.loading.value, false);
});

test('a late response cannot replace a newer page', async t => {
  const state = drawer(t);
  const first = state.load();
  const second = state.load();
  state.requests[1].resolve({ items: [{ id: 'new' }], total: 2 });
  await second;
  state.requests[0].resolve({ items: [{ id: 'old' }], total: 2 });
  await first;
  assert.equal(state.logs.value[0].id, 'new');
});
