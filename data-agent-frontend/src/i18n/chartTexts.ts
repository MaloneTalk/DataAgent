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

import { translate } from '@/i18n';
import type { ChartTexts } from '@/utils/chart/shared';

export function createChartTexts(): ChartTexts {
  return {
    referenceLabels: {
      constant: translate('chat.chart.reference'),
      average: translate('chat.chart.average'),
      min: translate('chat.chart.min'),
      max: translate('chat.chart.max'),
    },
    waterfall: {
      aria: (title, count, details) =>
        translate('chat.chart.waterfallAria', { title, count, details }),
      detail: point =>
        translate('chat.chart.waterfallDetail', {
          name: point.name,
          value: point.value[2],
          total: point.value[4],
        }),
      detailSeparator: translate('chat.chart.detailSeparator'),
      more: translate('chat.chart.waterfallMore'),
      end: translate('chat.chart.waterfallEnd'),
      total: translate('chat.chart.waterfallTotal'),
      fieldSpan: translate('chat.chart.waterfallFieldSpan'),
      fieldStart: translate('chat.chart.waterfallFieldStart'),
      fieldEnd: translate('chat.chart.waterfallFieldEnd'),
      invalidValue: translate('chat.chart.waterfallInvalidValue'),
      outOfRange: translate('chat.chart.waterfallOutOfRange'),
    },
    heatmapRequiresY: translate('chat.chart.heatmapRequiresY'),
  };
}
