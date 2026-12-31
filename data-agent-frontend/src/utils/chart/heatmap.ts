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
import { numberOrNull, zoomOptions } from './shared';

export function buildHeatmapOption(
  spec: Spec,
  rows: Row[],
  texts: ChartTexts = DEFAULT_CHART_TEXTS,
): EChartsOption {
  const yField = spec.options?.heatmapYField;
  if (!yField) throw new Error(texts.heatmapRequiresY);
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
    visualMap: heatmapScale(data.map(point => point.value[2])),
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

/** 跨零矩阵使用对称色域，让中性色代表 0；NULL 与空矩阵不填充数据。 */
function heatmapScale(values: number[]): EChartsOption['visualMap'] {
  if (!values.length) return undefined;
  const min = Math.min(...values);
  const max = Math.max(...values);
  const colors =
    min === 0 && max === 0
      ? ['#f5f7fa', '#f5f7fa']
      : min < 0
        ? max > 0
          ? ['#c23531', '#f5f7fa', '#5470c6']
          : ['#c23531', '#f5f7fa']
        : ['#f5f7fa', '#5470c6'];
  const crossesZero = min < 0 && max > 0;
  const extent = Math.max(Math.abs(min), Math.abs(max));
  return {
    type: 'continuous',
    min: crossesZero ? -extent : min,
    max: crossesZero ? extent : max,
    dimension: 2,
    calculable: true,
    orient: 'horizontal',
    left: 'center',
    bottom: 0,
    inRange: { color: colors },
  };
}
