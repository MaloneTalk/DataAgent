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

const metric = {
  title: 'Metrics',
  helpTitle: 'Metrics',
  helpContent:
    'are unified calculation rules for metrics. They define business names, calculation methods, result types, units, multipliers, currencies, filters, and time fields for the Agent to search when generating SQL.',
  selectDatasource: 'Select datasource',
  keywordPlaceholder: 'Search by name / key / alias',
  addMetric: 'Add metric',
  total: '{total} metrics',
  datasourceLoadFailed: 'Failed to load datasources: {message}',
  noDatasource: 'No datasource available. Add a datasource in Datasource Management first.',
  deleteConfirm: 'Are you sure you want to delete metric {name}?',
  deleteSuccess: 'Metric deleted',
  loadFailed: 'Failed to load metrics: {error}',
  notConfigured: 'Not configured',
  columns: {
    metricKey: 'Metric Key',
    name: 'Metric Name',
    definitionType: 'Definition',
    calculationType: 'Calculation Type',
    valueType: 'Value Type',
    unit: 'Unit',
    resultMultiplier: 'Result Multiplier',
    currencyCode: 'Currency',
    aliases: 'Aliases',
    measureExpr: 'Measure',
    filters: 'Filter',
    timeField: 'Time Field',
    description: 'Description',
  },
  definitionType: {
    SQL: 'Base Metric',
    FORMULA: 'Derived Metric',
  },
  calculationType: {
    EXPRESSION: 'Standard Expression',
    DISTINCT_COUNT: 'Distinct Count',
    RATIO: 'Numerator/Denominator',
    SNAPSHOT: 'Snapshot',
  },
  valueType: {
    NUMBER: 'Number',
    MONEY: 'Amount',
    PERCENT: 'Percentage',
  },
  form: {
    editTitle: 'Edit Metric',
    createTitle: 'Add Metric',
    metricKey: 'Metric Key',
    metricKeyPlaceholder: 'Stable identifier, e.g. sales; must be unique',
    name: 'Metric Name',
    namePlaceholder: 'Include key qualifiers, e.g. Net sales after refunds',
    aliases: 'Aliases',
    aliasesPlaceholder: 'Equivalent names only, e.g. Net sales, Sales after refunds',
    definitionType: 'Definition',
    definitionMode: {
      SQL: 'Base Metric',
      FORMULA: 'Reference Formula',
    },
    sourceTable: 'Source Table',
    sourceTableHint: 'Bind a source table to break down physical field dependencies.',
    formula: 'Reference Formula',
    measure: 'Measure',
    formulaPlaceholder: 'e.g. metric.sales_amount / metric.order_count',
    measurePlaceholder: 'e.g. SUM(orders.amount_cent / 100)',
    formulaHint:
      'Supports arithmetic operations and parentheses. Referenced metrics from the same source table keep their own filters and time fields.',
    measureHint:
      'Supports aggregate functions and row-level operations, e.g. SUM(orders.amount_cent / 100).',
    calculationType: 'Calculation Type',
    calculationTypeHint:
      'Describes the calculation type; the complete measure expression and business rules are still required.',
    valueType: 'Value Type',
    valueTypePlaceholder: 'Not configured, please complete',
    unit: 'Standard Result Unit',
    unitPlaceholder: 'e.g. CNY, people, times',
    percentUnitHint: '1 represents a dimensionless ratio; 0.1234 is displayed as 12.34%.',
    resultMultiplier: 'Result Multiplier',
    resultMultiplierPlaceholder: 'e.g. 1 or 0.01',
    formulaMultiplierHint:
      "Uses each referenced metric's standard result; the multiplier of a derived metric is fixed at 1.",
    multiplierHint:
      'Standard result = raw measure result × multiplier. Enter 0.01 to convert cents to yuan; enter 1 if the expression already divides by 100. Up to 12 integer digits and 12 decimal places.',
    currencyCode: 'Currency',
    currencyCodePlaceholder: 'e.g. CNY, USD',
    currencyCodeHint:
      'Specifies the result currency; mixed currencies must be handled in the expression or filter.',
    filters: 'Filter Condition',
    filtersPlaceholder: "e.g. status='paid' AND is_test=0",
    timeField: 'Time Field',
    timeFieldPlaceholder: 'e.g. settle_time',
    description: 'Description',
    descriptionPlaceholder:
      'Start with what sets this metric apart, such as how it handles refunds. Then describe which records and dates count.',
    selectDatasourceFirst: 'Please select a datasource first',
    updateSuccess: 'Metric updated',
    createSuccess: 'Metric created',
  },
  validation: {
    metricKeyRequired: 'Metric key is required',
    nameRequired: 'Metric name is required',
    calculationTypeRequired: 'Please select a calculation type',
    measureExprMax: 'Expression must be at most 500 characters',
    measureExprRequired: 'Please enter a reference formula',
    unitRequired: 'Please enter the standard result unit',
    multiplierPositive: 'Result multiplier must be positive',
    percentMultiplierOne: 'Percentage multiplier must be 1; multiply by 100 when displaying',
    currencyCodeMessage: 'Please enter a 3-letter currency code, e.g. CNY',
  },
  dependencies: {
    title: 'Metric Breakdown',
    subtitle: 'View the calculation sources and references of the metric',
    currentMetricAria: 'Current metric',
    derivedFormula: 'Derived Formula',
    measureExpression: 'Measure Expression',
    calculationDependencies: 'Calculation Dependencies',
    directDependencies: '{count} direct dependencies',
    sharedDependency: 'Shared dependency',
    noDependencies: 'No calculation dependencies',
    noSourceTableHint: 'No source table bound. Bind a source table to view field dependencies.',
    referencedBy: 'Referenced By',
    metricCount: '{count} metrics',
    noReferences: 'No direct references',
    nodeTypes: {
      SQL: 'Base Metric',
      FORMULA: 'Derived Metric',
      COLUMN: 'Physical Column',
    },
  },
  sourceTable: {
    placeholder: 'Select a synced source table',
    noPermission: 'No permission to read table semantics. Please contact the administrator.',
    loadFailed: 'Failed to load source tables: {error}',
    optionWithDescription: '{name} ({description})',
  },
};

export default metric;
