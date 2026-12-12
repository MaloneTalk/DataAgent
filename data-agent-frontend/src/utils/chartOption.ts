/*
 * Copyright (C) 2026 github.com/MaloneTalk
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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

import type {
  BarSeriesOption,
  DataZoomComponentOption,
  EChartsOption,
  SeriesOption,
} from 'echarts';
import type { ChartPayload } from '@/api/agent';

type Spec = ChartPayload['spec'];
type Row = ChartPayload['rows'][number];

/** 聊天和报告共用可 JSON 序列化的配置；不依赖 formatter 或自定义渲染函数。 */
export function buildChartOption({ spec, rows }: ChartPayload): EChartsOption {
  const common: EChartsOption = {
    aria: { enabled: true },
    tooltip: { trigger: 'item', renderMode: 'richText' },
    legend: { type: 'scroll', top: 0 },
  };
  if (spec.chartType === 'pie') {
    return {
      ...common,
      series: [
        {
          type: 'pie',
          radius: ['30%', '65%'],
          data: rows.map(row => ({
            name: String(row[spec.xField]),
            value: Number(row[spec.yFields[0]]),
          })),
        },
      ],
    };
  }
  if (spec.chartType === 'heatmap') return { ...common, ...heatmapOption(spec, rows) };
  if (spec.chartType === 'waterfall') return { ...common, ...waterfallOption(spec, rows) };
  return { ...common, ...cartesianOption(spec, rows) };
}

function numberOrNull(value: Row[string] | undefined): number | null {
  if (value == null) return null;
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

function groupRows(spec: Spec, rows: Row[]): Map<string, Row[]> {
  const groups = new Map<string, Row[]>();
  for (const row of rows) {
    const group = spec.seriesField ? String(row[spec.seriesField]) : '';
    if (!groups.has(group)) groups.set(group, []);
    groups.get(group)!.push(row);
  }
  return groups;
}

function cartesianOption(spec: Spec, rows: Row[]): EChartsOption {
  const categories = [...new Set(rows.map(row => String(row[spec.xField])))];
  const horizontal = spec.chartType === 'horizontal_bar';
  const combo = spec.chartType === 'combo';
  const lineFields = new Set(spec.options?.lineFields ?? []);
  const series = [...groupRows(spec, rows)].flatMap(([group, grouped]) =>
    spec.yFields.map(field => metricSeries(spec, field, group, grouped, categories)),
  );
  const categoryAxis = {
    type: 'category' as const,
    data: categories,
    axisLabel: { hideOverlap: true },
    inverse: horizontal,
  };
  const valueAxis = {
    type: 'value' as const,
    name: spec.yFields.length === 1 ? spec.yFields[0] : undefined,
  };
  return {
    tooltip: { trigger: spec.chartType === 'scatter' ? 'item' : 'axis', renderMode: 'richText' },
    grid: {
      left: 20,
      right: combo
        ? 65
        : spec.options?.dataZoom && (horizontal || spec.chartType === 'scatter')
          ? 45
          : 20,
      top: 45,
      bottom: spec.options?.dataZoom && !horizontal ? 60 : 20,
      containLabel: true,
    },
    xAxis:
      spec.chartType === 'scatter'
        ? { type: 'value', name: spec.xField }
        : horizontal
          ? valueAxis
          : categoryAxis,
    yAxis: horizontal
      ? categoryAxis
      : combo
        ? [
            {
              type: 'value',
              name: spec.yFields.filter(field => !lineFields.has(field)).join(' / '),
              position: 'left',
            },
            {
              type: 'value',
              name: [...lineFields].join(' / '),
              position: 'right',
              splitLine: { show: false },
            },
          ]
        : valueAxis,
    dataZoom: zoomOptions(spec),
    series,
  };
}

function metricSeries(
  spec: Spec,
  field: string,
  group: string,
  rows: Row[],
  categories: string[],
): SeriesOption {
  const byCategory = new Map(rows.map(row => [String(row[spec.xField]), row]));
  const scatter = spec.chartType === 'scatter';
  const line =
    spec.chartType === 'line' ||
    (spec.chartType === 'combo' && spec.options?.lineFields?.includes(field));
  const points = rows.flatMap(row => {
    const x = numberOrNull(row[spec.xField]);
    const y = numberOrNull(row[field]);
    return x == null || y == null ? [] : [[x, y]];
  });
  const values = scatter
    ? points.map(point => point[1])
    : categories.map(category => numberOrNull(byCategory.get(category)?.[field]));
  return {
    type: scatter ? 'scatter' : line ? 'line' : 'bar',
    name: spec.seriesField ? `${group} · ${field}` : field,
    data: scatter ? points : values,
    ...(spec.chartType === 'stacked_bar' ? { stack: 'all-measures' } : {}),
    ...(spec.chartType === 'combo' ? { yAxisIndex: line ? 1 : 0 } : {}),
    markLine: referenceLines(spec, field, values, spec.chartType === 'horizontal_bar'),
  } as SeriesOption;
}

/** 参考线按单系列原值计算，避免堆叠值或缩放筛选改变平均值和极值含义。 */
function referenceLines(
  spec: Spec,
  field: string,
  values: (number | null)[],
  horizontal = false,
): BarSeriesOption['markLine'] {
  const numbers = values.filter((value): value is number => value != null);
  const labels = { constant: '参考值', average: '平均值', min: '最小值', max: '最大值' };
  const data = (spec.options?.referenceLines ?? []).flatMap(line => {
    if (line.field !== field) return [];
    if (spec.chartType === 'waterfall' && line.type !== 'constant') return [];
    const value =
      line.type === 'constant'
        ? line.value
        : !numbers.length
          ? undefined
          : line.type === 'min'
            ? Math.min(...numbers)
            : line.type === 'max'
              ? Math.max(...numbers)
              : numbers.reduce((sum, number) => sum + number / numbers.length, 0);
    if (value == null || !Number.isFinite(value)) return [];
    return [
      {
        name: line.label || `${field} ${labels[line.type]}`,
        ...(horizontal ? { xAxis: value } : { yAxis: value }),
      },
    ];
  });
  return data.length
    ? {
        silent: true,
        symbol: 'none',
        lineStyle: { type: 'dashed' },
        label: { show: true, formatter: '{b}: {c}' },
        data,
      }
    : undefined;
}

/** 分类图缩放类别轴，散点和热力图缩放双轴；瀑布只改变视窗，不重新过滤累计基线。 */
function zoomOptions(spec: Spec): DataZoomComponentOption[] {
  if (!spec.options?.dataZoom || spec.chartType === 'pie') return [];
  const horizontal = spec.chartType === 'horizontal_bar';
  const axes: ('x' | 'y')[] =
    spec.chartType === 'scatter' || spec.chartType === 'heatmap'
      ? ['x', 'y']
      : [horizontal ? 'y' : 'x'];
  const filterMode =
    spec.chartType === 'waterfall' || spec.chartType === 'heatmap' ? 'none' : 'filter';
  return axes.flatMap(axis => {
    const index = axis === 'x' ? { xAxisIndex: 0 } : { yAxisIndex: 0 };
    return [
      { type: 'inside', ...index, filterMode },
      {
        type: 'slider',
        ...index,
        filterMode,
        ...(axis === 'x'
          ? { bottom: spec.chartType === 'heatmap' ? 45 : 4, height: 18 }
          : { right: 4, width: 16 }),
      },
    ] as DataZoomComponentOption[];
  });
}

function heatmapOption(spec: Spec, rows: Row[]): EChartsOption {
  const yField = spec.options?.heatmapYField;
  if (!yField) throw new Error('热力图需要第二类别字段');
  const categories = [...new Set(rows.map(row => String(row[spec.xField])))];
  const yCategories = [...new Set(rows.map(row => String(row[yField])))];
  const xIndex = new Map(categories.map((value, index) => [value, index]));
  const yIndex = new Map(yCategories.map((value, index) => [value, index]));
  const data = rows.flatMap(row => {
    const value = numberOrNull(row[spec.yFields[0]]);
    // NULL 和缺失组合保留空白，不能补成真实的零值。
    return value == null
      ? []
      : [
          {
            name: `${String(row[spec.xField])} / ${String(row[yField])}`,
            value: [xIndex.get(String(row[spec.xField]))!, yIndex.get(String(row[yField]))!, value],
          },
        ];
  });
  const values = data.map(point => point.value[2]);
  const min = values.length ? Math.min(...values) : undefined;
  const max = values.length ? Math.max(...values) : undefined;
  const colors =
    min === 0 && max === 0
      ? ['#f5f7fa', '#f5f7fa']
      : min != null && min < 0
        ? max != null && max > 0
          ? ['#c23531', '#f5f7fa', '#5470c6']
          : ['#c23531', '#f5f7fa']
        : ['#f5f7fa', '#5470c6'];
  // 跨零矩阵使用对称色域，让中性色确实代表 0；数据值本身保持不变。
  const crossesZero = min != null && max != null && min < 0 && max > 0;
  const extent = Math.max(Math.abs(min ?? 0), Math.abs(max ?? 0));
  return {
    legend: { show: false },
    grid: {
      left: 20,
      right: spec.options?.dataZoom ? 45 : 20,
      top: 30,
      bottom: spec.options?.dataZoom ? 100 : 65,
      containLabel: true,
    },
    xAxis: {
      type: 'category',
      data: categories,
      name: spec.xField,
      axisLabel: { hideOverlap: true },
    },
    yAxis: { type: 'category', data: yCategories, name: yField, axisLabel: { hideOverlap: true } },
    visualMap:
      min == null || max == null
        ? undefined
        : {
            type: 'continuous',
            min: crossesZero ? -extent : min,
            max: crossesZero ? extent : max,
            dimension: 2,
            calculable: true,
            orient: 'horizontal',
            left: 'center',
            bottom: 0,
            inRange: { color: colors },
          },
    dataZoom: zoomOptions(spec),
    series: [
      {
        type: 'heatmap',
        name: spec.yFields[0],
        dimensions: [
          { name: '__x', displayName: spec.xField, type: 'ordinal' },
          { name: '__y', displayName: yField, type: 'ordinal' },
          { name: '__value', displayName: spec.yFields[0] },
        ],
        encode: { x: 0, y: 1, value: 2, tooltip: [2] },
        data,
      },
    ],
  };
}

/** 按原行序计算完整累计，并单独保留原增减值或绝对总计供展示使用。 */
function waterfallRows(spec: Spec, rows: Row[]) {
  const field = spec.yFields[0];
  const categories = rows.map(row => String(row[spec.xField]));
  const base: number[][] = [];
  let cumulative = 0;
  const data = rows.map((row, index) => {
    const value = numberOrNull(row[field]);
    if (value == null) throw new Error('瀑布图需要完整数值');
    const total =
      !!spec.options?.totalField &&
      (row[spec.options.totalField] === true || row[spec.options.totalField] === 1);
    const start = total ? 0 : cumulative;
    const end = total ? value : cumulative + value;
    if (!Number.isFinite(end)) throw new Error('瀑布图累计值超出可显示范围');
    cumulative = end;
    base.push([index, Math.min(start, end)]);
    return {
      name: `${categories[index]}${total ? '（总计）' : ''}`,
      value: [index, Math.abs(end - start), value, start, end],
      itemStyle: { color: total ? '#5470c6' : value < 0 ? '#ee6666' : '#91cc75' },
    };
  });
  return { categories, base, data };
}

/** 只用一个可见系列，缩放仅改变视窗，避免跨零或空值堆叠改变累计基线。 */
function waterfallOption(spec: Spec, rows: Row[]): EChartsOption {
  const field = spec.yFields[0];
  const { categories, base, data } = waterfallRows(spec, rows);
  return {
    aria: {
      enabled: true,
      label: {
        description:
          `${spec.title}，瀑布图，共${data.length}项。` +
          data
            .slice(0, 10)
            .map(point => `${point.name}，原值${point.value[2]}，累计${point.value[4]}`)
            .join('；') +
          (data.length > 10 ? '；仅朗读前10项。' : '。'),
      },
    },
    legend: { data: [field], top: 0 },
    tooltip: { trigger: 'item', renderMode: 'richText' },
    grid: {
      left: 20,
      right: 20,
      top: 45,
      bottom: spec.options?.dataZoom ? 60 : 20,
      containLabel: true,
    },
    xAxis: { type: 'category', data: categories, axisLabel: { hideOverlap: true } },
    yAxis: { type: 'value', name: field },
    dataZoom: zoomOptions(spec),
    series: [
      {
        type: 'bar',
        name: '__waterfall_base',
        stack: 'waterfall',
        stackStrategy: 'all',
        silent: true,
        itemStyle: { color: 'transparent' },
        emphasis: { disabled: true },
        tooltip: { show: false },
        encode: { x: 0, y: 1 },
        data: base,
      },
      {
        type: 'bar',
        name: field,
        stack: 'waterfall',
        stackStrategy: 'all',
        dimensions: [
          { name: '__category', displayName: spec.xField, type: 'ordinal' },
          { name: '__span', displayName: '图形跨度' },
          { name: '__value', displayName: field },
          { name: '__start', displayName: '起点' },
          { name: '__end', displayName: '累计终点' },
        ],
        encode: { x: 0, y: 1, tooltip: [2, 3, 4] },
        label: { show: true, position: 'top', formatter: '{@[2]}' },
        markLine: referenceLines(spec, field, []),
        data,
      },
    ],
  };
}
