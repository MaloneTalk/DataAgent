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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

import type { EChartsOption } from 'echarts';
import type { ChartTexts, Row, Spec } from './shared';
import { DEFAULT_CHART_TEXTS } from './shared';
import { numberOrNull, referenceLines, zoomOptions } from './shared';

/** 只用一个可见系列，缩放仅改变视窗，避免跨零或空值堆叠改变累计基线。 */
export function buildWaterfallOption(
  spec: Spec,
  rows: Row[],
  texts: ChartTexts = DEFAULT_CHART_TEXTS,
): EChartsOption {
  const field = spec.yFields[0];
  const { categories, base, data } = waterfallRows(spec, rows, texts);
  return {
    aria: {
      enabled: true,
      label: {
        description: texts.waterfall.aria(
          spec.title,
          data.length,
          data
            .slice(0, 10)
            .map(point => texts.waterfall.detail(point))
            .join(texts.waterfall.detailSeparator) +
            (data.length > 10 ? texts.waterfall.more : texts.waterfall.end),
        ),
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
          { name: '__span', displayName: texts.waterfall.fieldSpan },
          { name: '__value', displayName: field },
          { name: '__start', displayName: texts.waterfall.fieldStart },
          { name: '__end', displayName: texts.waterfall.fieldEnd },
        ],
        encode: { x: 0, y: 1, tooltip: [2, 3, 4] },
        label: { show: true, position: 'top', formatter: '{@[2]}' },
        markLine: referenceLines(spec, field, [], false, texts.referenceLabels),
        data,
      },
    ],
  };
}

/** 按原行序计算完整累计，并单独保留原增减值或绝对总计供展示使用。 */
function waterfallRows(spec: Spec, rows: Row[], texts: ChartTexts) {
  const field = spec.yFields[0];
  const categories = rows.map(row => String(row[spec.xField]));
  const base: number[][] = [];
  let cumulative = 0;
  const data = rows.map((row, index) => {
    const value = numberOrNull(row[field]);
    if (value == null) throw new Error(texts.waterfall.invalidValue);
    const total =
      !!spec.options?.totalField &&
      (row[spec.options.totalField] === true || row[spec.options.totalField] === 1);
    const start = total ? 0 : cumulative;
    const end = total ? value : cumulative + value;
    if (!Number.isFinite(end)) throw new Error(texts.waterfall.outOfRange);
    cumulative = end;
    base.push([index, Math.min(start, end)]);
    return {
      name: `${categories[index]}${total ? texts.waterfall.total : ''}`,
      value: [index, Math.abs(end - start), value, start, end],
      itemStyle: { color: total ? '#5470c6' : value < 0 ? '#ee6666' : '#91cc75' },
    };
  });
  return { categories, base, data };
}
