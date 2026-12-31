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

import { ref } from 'vue';
import { useDatasource } from './useDatasource';

export function useDatasourceSelection(load?: Parameters<typeof useDatasource>[0]) {
  const datasource = useDatasource(load);
  const selectedDatasourceId = ref<number>();

  async function loadSelection(preferredId?: number) {
    await datasource.fetchList();
    const options = datasource.list.value;
    const selected = options.find(item => item.id === (preferredId ?? selectedDatasourceId.value));
    selectedDatasourceId.value =
      selected?.id ?? options.find(item => item.status === 'ACTIVE')?.id ?? options[0]?.id;
  }

  return { ...datasource, selectedDatasourceId, loadSelection };
}
