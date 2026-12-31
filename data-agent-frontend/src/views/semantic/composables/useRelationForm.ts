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

import { computed, reactive, ref, type Ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { useFieldErrors } from '@/composables/useFieldErrors';
import { translate } from '@/i18n';
import {
  createLogicalRelation,
  deleteLogicalRelation,
  updateLogicalRelation,
  updateLogicalRelationEnabled,
  type BindLogicalTableRelationRequest,
  type LogicalTableRelationResponse,
  type RelationWorkspaceColumnResponse,
  type UpdateLogicalTableRelationRequest,
} from '@/api/semantic';
import type { RelationDragCreatePayload, RelationForm, TableNodeLayout } from '../types';

interface RelationFormOptions {
  selectedDatasourceId: Ref<number | undefined>;
  relationNodes: Ref<TableNodeLayout[]>;
  loadRelationData: () => Promise<void>;
}

export function useRelationForm(options: RelationFormOptions) {
  const { selectedDatasourceId, relationNodes, loadRelationData } = options;
  const selectedRelation = ref<LogicalTableRelationResponse | null>(null);
  const relationDialogVisible = ref(false);
  const relationSubmitLoading = ref(false);
  const relationForm = reactive<RelationForm>({
    sourceTableName: '',
    sourceColumnNames: [],
    targetTableName: '',
    targetColumnNames: [],
    relationType: '',
    description: '',
    enabled: true,
  });
  const {
    fieldErrors: relationFieldErrors,
    clearFieldErrors: clearRelationFieldErrors,
    applyFieldErrors: applyRelationFieldErrors,
  } = useFieldErrors(relationForm);

  const draftRelation = computed(() => {
    if (
      !relationForm.sourceTableName ||
      !relationForm.targetTableName ||
      relationForm.sourceColumnNames.length === 0 ||
      relationForm.targetColumnNames.length === 0
    )
      return null;
    return {
      sourceTableName: relationForm.sourceTableName,
      sourceColumnNames: [...relationForm.sourceColumnNames],
      targetTableName: relationForm.targetTableName,
      targetColumnNames: [...relationForm.targetColumnNames],
      relationType: relationForm.relationType,
      enabled: relationForm.enabled,
    };
  });

  function findRelationColumns(tableName: string): RelationWorkspaceColumnResponse[] {
    return relationNodes.value.find(node => node.tableName === tableName)?.columns ?? [];
  }
  const relationSourceColumns = computed(() => findRelationColumns(relationForm.sourceTableName));
  const relationTargetColumns = computed(() => findRelationColumns(relationForm.targetTableName));

  function resetRelationForm() {
    relationDialogVisible.value = false;
    clearRelationFieldErrors();
    Object.assign(relationForm, {
      sourceTableName: '',
      sourceColumnNames: [],
      targetTableName: '',
      targetColumnNames: [],
      relationType: '',
      description: '',
      enabled: true,
    });
    selectedRelation.value = null;
  }

  function handleSourceTableChange() {
    relationForm.sourceColumnNames = [];
  }

  function handleTargetTableChange() {
    relationForm.targetColumnNames = [];
  }

  function handleDragCreateRelation(payload: RelationDragCreatePayload) {
    clearRelationFieldErrors();
    if (payload.sourceTableName === payload.targetTableName) {
      ElMessage.warning(translate('semantic.relation.sameTableDrag'));
      return;
    }
    Object.assign(relationForm, {
      sourceTableName: payload.sourceTableName,
      sourceColumnNames: [payload.sourceColumnName],
      targetTableName: payload.targetTableName,
      targetColumnNames: [payload.targetColumnName],
      relationType: '',
      description: '',
      enabled: true,
    });
    selectedRelation.value = null;
    relationDialogVisible.value = true;
  }

  function handleEditRelation(relation: LogicalTableRelationResponse) {
    clearRelationFieldErrors();
    if (relation.source === 'physical') {
      ElMessage.warning(translate('semantic.relation.physicalEditNotSupported'));
      return;
    }
    if (typeof relation.id !== 'number') {
      ElMessage.error(translate('semantic.relation.missingIdEdit'));
      return;
    }
    selectedRelation.value = relation;
    Object.assign(relationForm, {
      sourceTableName: relation.sourceTableName,
      sourceColumnNames: [...relation.sourceColumnNames],
      targetTableName: relation.targetTableName,
      targetColumnNames: [...relation.targetColumnNames],
      relationType: relation.relationType === 'foreign_key' ? '' : relation.relationType,
      description: relation.description ?? '',
      enabled: relation.enabled,
    });
    relationDialogVisible.value = true;
  }

  async function handleSubmitRelation() {
    clearRelationFieldErrors();
    if (typeof selectedDatasourceId.value !== 'number') return;
    if (relationForm.sourceTableName === relationForm.targetTableName) {
      ElMessage.warning(translate('semantic.relation.sameTable'));
      return;
    }
    if (relationForm.sourceColumnNames.length !== relationForm.targetColumnNames.length) {
      ElMessage.warning(translate('semantic.relation.columnCountMismatch'));
      return;
    }
    if (!relationForm.relationType) {
      ElMessage.warning(translate('semantic.relation.relationTypeRequired'));
      return;
    }

    relationSubmitLoading.value = true;
    try {
      const payload: BindLogicalTableRelationRequest | UpdateLogicalTableRelationRequest = {
        datasourceId: selectedDatasourceId.value,
        sourceColumnNames: [...relationForm.sourceColumnNames],
        targetTableName: relationForm.targetTableName,
        targetColumnNames: [...relationForm.targetColumnNames],
        relationType: relationForm.relationType,
        description: relationForm.description.trim(),
        enabled: relationForm.enabled,
      };
      if (selectedRelation.value) {
        const relationId = selectedRelation.value.id;
        if (typeof relationId !== 'number') {
          ElMessage.error(translate('semantic.relation.missingIdUpdate'));
          return;
        }
        await updateLogicalRelation(relationForm.sourceTableName, { ...payload, relationId });
        ElMessage.success(translate('semantic.relation.updated'));
      } else {
        await createLogicalRelation(relationForm.sourceTableName, payload);
        ElMessage.success(translate('semantic.relation.created'));
      }
      relationDialogVisible.value = false;
      resetRelationForm();
      await loadRelationData();
    } catch (error) {
      applyRelationFieldErrors(error);
    } finally {
      relationSubmitLoading.value = false;
    }
  }

  async function handleDeleteRelation(relation: LogicalTableRelationResponse) {
    const datasourceId = selectedDatasourceId.value;
    if (relation.source === 'physical') {
      ElMessage.warning(translate('semantic.relation.physicalDeleteNotSupported'));
      return;
    }
    if (typeof relation.id !== 'number' || typeof datasourceId !== 'number') {
      ElMessage.error(translate('semantic.relation.missingIdDelete'));
      return;
    }
    try {
      await ElMessageBox.confirm(
        translate('semantic.relation.deleteConfirm', {
          source: relation.sourceTableName,
          target: relation.targetTableName,
        }),
        translate('common.tip'),
        {
          type: 'warning',
          confirmButtonText: translate('common.confirm'),
          cancelButtonText: translate('common.cancel'),
        },
      );
      await deleteLogicalRelation(datasourceId, relation.sourceTableName, relation.id);
      ElMessage.success(translate('semantic.relation.deleted'));
      if (datasourceId !== selectedDatasourceId.value) return;
      await loadRelationData();
    } catch {
      // ignore cancel
    }
  }

  async function handleToggleRelationEnabled(
    relation: LogicalTableRelationResponse,
    value: boolean,
  ) {
    const datasourceId = selectedDatasourceId.value;
    if (relation.source === 'physical') {
      ElMessage.warning(translate('semantic.relation.physicalToggleNotSupported'));
      return;
    }
    if (typeof relation.id !== 'number' || typeof datasourceId !== 'number') {
      ElMessage.error(translate('semantic.relation.missingIdToggle'));
      return;
    }
    await updateLogicalRelationEnabled(relation.sourceTableName, {
      datasourceId,
      relationId: relation.id,
      enabled: value,
    });
    ElMessage.success(
      value
        ? translate('semantic.relation.enabledSuccess')
        : translate('semantic.relation.disabledSuccess'),
    );
    if (datasourceId !== selectedDatasourceId.value) return;
    await loadRelationData();
  }

  return {
    selectedRelation,
    relationDialogVisible,
    relationSubmitLoading,
    relationForm,
    relationFieldErrors,
    relationSourceColumns,
    relationTargetColumns,
    draftRelation,
    resetRelationForm,
    handleSourceTableChange,
    handleTargetTableChange,
    handleDragCreateRelation,
    handleEditRelation,
    handleSubmitRelation,
    handleDeleteRelation,
    handleToggleRelationEnabled,
  };
}
