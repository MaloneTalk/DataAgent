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

import type { EChartsOption, SeriesOption } from 'echarts';
import type { ChartTexts, Row, Spec } from './shared';
import { DEFAULT_CHART_TEXTS } from './shared';
import { numberOrNull, referenceLines, zoomOptions } from './shared';

export function buildCartesianOption(
  spec: Spec,
  rows: Row[],
  texts: ChartTexts = DEFAULT_CHART_TEXTS,
): EChartsOption {
  const categories = [...new Set(rows.map(row => String(row[spec.xField])))];
  const horizontal = spec.chartType === 'horizontal_bar';
  const combo = spec.chartType === 'combo';
  const lineFields = new Set(spec.options?.lineFields ?? []);
  const series = [...groupRows(spec, rows)].flatMap(([group, grouped]) =>
    spec.yFields.map(field => metricSeries(spec, field, group, grouped, categories, texts)),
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

function groupRows(spec: Spec, rows: Row[]): Map<string, Row[]> {
  const groups = new Map<string, Row[]>();
  for (const row of rows) {
    const group = spec.seriesField ? String(row[spec.seriesField]) : '';
    if (!groups.has(group)) groups.set(group, []);
    groups.get(group)!.push(row);
  }
  return groups;
}

function metricSeries(
  spec: Spec,
  field: string,
  group: string,
  rows: Row[],
  categories: string[],
  texts: ChartTexts,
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
    markLine: referenceLines(
      spec,
      field,
      values,
      spec.chartType === 'horizontal_bar',
      texts.referenceLabels,
    ),
  } as SeriesOption;
}
