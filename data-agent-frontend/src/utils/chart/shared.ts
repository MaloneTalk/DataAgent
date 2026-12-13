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

import type { BarSeriesOption, DataZoomComponentOption } from 'echarts';
import type { ChartPayload } from '@/api/agent';

export type Spec = ChartPayload['spec'];
export type Row = ChartPayload['rows'][number];

export function numberOrNull(value: Row[string] | undefined): number | null {
  if (value == null) return null;
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

/** 参考线按单系列原值计算，避免堆叠值或缩放筛选改变平均值和极值含义。 */
export function referenceLines(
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
export function zoomOptions(spec: Spec): DataZoomComponentOption[] {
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
