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
import type { ChartPayload } from '@/api/agent';
import { buildCartesianOption } from './chart/cartesian';
import { buildHeatmapOption } from './chart/heatmap';
import { buildPieOption } from './chart/pie';
import { buildWaterfallOption } from './chart/waterfall';
import { DEFAULT_CHART_TEXTS, type ChartTexts } from './chart/shared';

/** 聊天和报告共用可 JSON 序列化的配置；不依赖 formatter 或自定义渲染函数。 */
export function buildChartOption(
  { spec, rows }: ChartPayload,
  texts: ChartTexts = DEFAULT_CHART_TEXTS,
): EChartsOption {
  const common: EChartsOption = {
    aria: { enabled: true },
    tooltip: { trigger: 'item', renderMode: 'richText' },
    legend: { type: 'scroll', top: 0 },
  };
  switch (spec.chartType) {
    case 'pie':
      return { ...common, ...buildPieOption(spec, rows) };
    case 'heatmap':
      return { ...common, ...buildHeatmapOption(spec, rows, texts) };
    case 'waterfall':
      return { ...common, ...buildWaterfallOption(spec, rows, texts) };
    default:
      return { ...common, ...buildCartesianOption(spec, rows, texts) };
  }
}
