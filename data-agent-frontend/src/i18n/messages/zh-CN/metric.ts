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
  title: '指标口径',
  helpTitle: '指标口径',
  helpContent:
    '是指标的统一计算规则。它定义业务叫法、计算方式、结果类型、单位、倍率、币种、过滤条件和时间字段，供 Agent 生成 SQL 时检索使用。',
  selectDatasource: '选择数据源',
  keywordPlaceholder: '按名称 / key / 同义词搜索',
  addMetric: '新增指标',
  total: '共 {total} 个指标',
  datasourceLoadFailed: '数据源加载失败：{message}',
  noDatasource: '暂无数据源，请先在「数据源管理」中添加数据源',
  deleteConfirm: '确定要删除指标口径 {name} 吗？',
  deleteSuccess: '指标口径已删除',
  loadFailed: '指标口径加载失败：{error}',
  notConfigured: '未配置',
  columns: {
    metricKey: '指标 Key',
    name: '指标名称',
    definitionType: '定义模式',
    calculationType: '计算方式',
    valueType: '结果类型',
    unit: '标准单位',
    resultMultiplier: '结果倍率',
    currencyCode: '币种',
    aliases: '同义词',
    measureExpr: '度量',
    filters: '过滤',
    timeField: '时间字段',
    description: '说明',
  },
  definitionType: {
    SQL: '基础口径',
    FORMULA: '派生指标',
  },
  calculationType: {
    EXPRESSION: '普通表达式',
    DISTINCT_COUNT: '去重计数',
    RATIO: '分子分母计算',
    SNAPSHOT: '快照',
  },
  valueType: {
    NUMBER: '普通数值',
    MONEY: '金额',
    PERCENT: '百分比',
  },
  form: {
    editTitle: '编辑指标口径',
    createTitle: '新增指标口径',
    metricKey: '指标 Key',
    metricKeyPlaceholder: '稳定标识,如 sales,不可重复',
    name: '指标名称',
    namePlaceholder: '保留口径限定，如净销售额（扣除退款）',
    aliases: '同义词',
    aliasesPlaceholder: '仅填同一口径的别名，用逗号分隔，如净销售额,退款后销售额',
    definitionType: '定义模式',
    definitionMode: {
      SQL: '基础口径',
      FORMULA: '引用公式',
    },
    sourceTable: '来源表',
    sourceTableHint: '绑定来源表后可拆解物理字段依赖。',
    formula: '引用公式',
    measure: '度量',
    formulaPlaceholder: '如 metric.sales_amount / metric.order_count',
    measurePlaceholder: '如 SUM(orders.amount_cent / 100)',
    formulaHint: '支持四则运算和括号；引用同一来源表的指标，各依赖保留自身的过滤条件和时间口径。',
    measureHint: '支持聚合函数及行级运算，例如 SUM(orders.amount_cent / 100)。',
    calculationType: '计算方式',
    calculationTypeHint: '用于说明计算方式，仍须填写完整度量表达式及业务规则。',
    valueType: '结果类型',
    valueTypePlaceholder: '未配置，请补充',
    unit: '标准结果单位',
    unitPlaceholder: '如 元、人、次',
    percentUnitHint: '1 表示无量纲比值，0.1234 展示为 12.34%。',
    resultMultiplier: '结果倍率',
    resultMultiplierPlaceholder: '如 1 或 0.01',
    formulaMultiplierHint: '引用各指标的标准结果，派生指标倍率固定为1。',
    multiplierHint:
      '标准结果 = 度量表达式原始结果 × 倍率。分转元填 0.01；表达式已除以100则填1。最多12位整数和12位小数。',
    currencyCode: '币种',
    currencyCodePlaceholder: '如 CNY、USD',
    currencyCodeHint: '指定结果币种；混合币种须在表达式或过滤条件中处理。',
    filters: '过滤条件',
    filtersPlaceholder: "如 status='paid' AND is_test=0",
    timeField: '时间字段',
    timeFieldPlaceholder: '如 settle_time',
    description: '说明',
    descriptionPlaceholder: '先写与相近指标的区别，如是否扣除退款，再说明统计范围和时间依据',
    selectDatasourceFirst: '请先选择数据源',
    updateSuccess: '指标口径已更新',
    createSuccess: '指标口径已创建',
  },
  validation: {
    metricKeyRequired: '指标 key 不能为空',
    nameRequired: '指标名称不能为空',
    calculationTypeRequired: '请选择计算方式',
    measureExprMax: '表达式最多500个字符',
    measureExprRequired: '请填写引用公式',
    unitRequired: '请填写标准结果单位',
    multiplierPositive: '结果倍率必须为正数',
    percentMultiplierOne: '百分比倍率必须为1，展示时再乘以100',
    currencyCodeMessage: '请填写3位币种代码，如 CNY',
  },
  dependencies: {
    title: '指标拆解',
    subtitle: '查看指标的计算来源与引用关系',
    currentMetricAria: '当前指标',
    derivedFormula: '派生公式',
    measureExpression: '度量表达式',
    calculationDependencies: '计算依赖',
    directDependencies: '{count} 个直接依赖',
    sharedDependency: '共享依赖',
    noDependencies: '暂无计算依赖',
    noSourceTableHint: '尚未绑定来源表，绑定后可查看字段依赖。',
    referencedBy: '被哪些指标引用',
    metricCount: '{count} 个指标',
    noReferences: '暂无直接引用',
    nodeTypes: {
      SQL: '基础指标',
      FORMULA: '派生指标',
      COLUMN: '物理字段',
    },
  },
  sourceTable: {
    placeholder: '选择已同步的来源表',
    noPermission: '无表语义读取权限，请联系管理员',
    loadFailed: '来源表加载失败：{error}',
    optionWithDescription: '{name}（{description}）',
  },
};

export default metric;
