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

import { translate } from '@/i18n';
import type {
  EditableLogicalTableRelationType,
  LogicalTableRelationType,
  SyncTableSemanticsResponse,
} from '@/api/semantic';

export const getLogicalRelationTypeOptions = (): Array<{
  label: string;
  value: EditableLogicalTableRelationType;
}> => [
  { label: translate('semantic.relationTypes.one_to_one'), value: 'one_to_one' },
  { label: translate('semantic.relationTypes.one_to_many'), value: 'one_to_many' },
  { label: translate('semantic.relationTypes.many_to_one'), value: 'many_to_one' },
  { label: translate('semantic.relationTypes.many_to_many'), value: 'many_to_many' },
];

const logicalRelationTypeKeys: Record<LogicalTableRelationType, string> = {
  foreign_key: 'semantic.relationTypes.foreign_key',
  one_to_one: 'semantic.relationTypes.one_to_one',
  one_to_many: 'semantic.relationTypes.one_to_many',
  many_to_one: 'semantic.relationTypes.many_to_one',
  many_to_many: 'semantic.relationTypes.many_to_many',
};

export const formatLogicalRelationType = (value: LogicalTableRelationType | string) => {
  const key = logicalRelationTypeKeys[value as LogicalTableRelationType];
  return key ? translate(key) : value;
};

export type SyncSummaryField = keyof Omit<SyncTableSemanticsResponse, 'results'>;

const syncSummaryFieldKeys: Record<SyncSummaryField, string> = {
  addedTables: 'semantic.sync.fields.addedTables',
  reactivatedTables: 'semantic.sync.fields.reactivatedTables',
  updatedTables: 'semantic.sync.fields.updatedTables',
  missingTablesMarked: 'semantic.sync.fields.missingTablesMarked',
  addedColumns: 'semantic.sync.fields.addedColumns',
  reactivatedColumns: 'semantic.sync.fields.reactivatedColumns',
  updatedColumns: 'semantic.sync.fields.updatedColumns',
  missingColumnsMarked: 'semantic.sync.fields.missingColumnsMarked',
};

export const allSyncSummaryFields: SyncSummaryField[] = [
  'addedTables',
  'reactivatedTables',
  'updatedTables',
  'missingTablesMarked',
  'addedColumns',
  'reactivatedColumns',
  'updatedColumns',
  'missingColumnsMarked',
];

export const physicalStatusSyncSummaryFields: SyncSummaryField[] = [
  'missingTablesMarked',
  'missingColumnsMarked',
];

export const buildSyncSummary = (
  result: SyncTableSemanticsResponse,
  fields: readonly SyncSummaryField[] = allSyncSummaryFields,
) =>
  fields
    .map(field => {
      const baseKey = syncSummaryFieldKeys[field];
      return translate('semantic.sync.summaryItem', {
        label: translate(`${baseKey}.label`),
        count: result[field],
        unit: translate(`${baseKey}.unit`),
      });
    })
    .join(translate('semantic.sync.summarySeparator'));
