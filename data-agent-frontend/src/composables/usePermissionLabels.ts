/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

import { useI18n } from 'vue-i18n';

const PERMISSION_MODULE_PREFIXES: Array<[string, string]> = [
  ['analysis:chat', 'aiAnalysis'],
  ['analysis:sql', 'sqlQuery'],
  ['analysis:python', 'pythonAnalysis'],
  ['analysis:session', 'sessions'],
  ['data:datasource', 'datasources'],
  ['data:csv', 'datasources'],
  ['data:schema', 'tableSchema'],
  ['semantic:domain', 'domains'],
  ['semantic:table', 'tableSemantic'],
  ['semantic:column', 'columnSemantic'],
  ['semantic:relation', 'relation'],
  ['semantic:metric', 'metric'],
  ['asset:report', 'report'],
  ['asset:export', 'tableExport'],
  ['asset:evidence', 'evidence'],
  ['sys:user', 'user'],
  ['sys:invite', 'user'],
  ['sys:role', 'role'],
  ['sys:mcp', 'mcp'],
  ['sys:model', 'model'],
  ['access:pat', 'pat'],
];

export function usePermissionLabels() {
  const { t, te, locale } = useI18n();

  function permissionName(code: string, fallback: string): string {
    void locale.value;
    const key = `system.permissions.codes.${code}`;
    return te(key) ? t(key) : fallback;
  }

  function permissionModuleName(code: string, fallback: string): string {
    void locale.value;
    const moduleKey = PERMISSION_MODULE_PREFIXES.find(([prefix]) => code.startsWith(prefix))?.[1];
    if (!moduleKey) return fallback;
    const key = `system.permissions.modules.${moduleKey}`;
    return te(key) ? t(key) : fallback;
  }

  function presetName(code: string, fallback: string): string {
    void locale.value;
    const key = `system.permissions.presets.${code}.name`;
    return te(key) ? t(key) : fallback;
  }

  function presetDescription(code: string, fallback: string): string {
    void locale.value;
    const key = `system.permissions.presets.${code}.description`;
    return te(key) ? t(key) : fallback;
  }

  return { permissionName, permissionModuleName, presetName, presetDescription };
}
