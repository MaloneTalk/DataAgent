/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 */
package io.github.malonetalk.service.metric.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.malonetalk.helper.metric.MetricMatcher;
import io.github.malonetalk.model.bo.MetricLookupBo.TermKey;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.LinkedHashMap;
import java.util.List;
import org.junit.jupiter.api.Test;

class MetricMatcherTest {

    @Test
    void matchesMetricWhenHintIsTheFullQuestion() {
        List<MetricInfoPo> metrics = List.of(metric("销售额", "流水,GMV,营收"));

        assertEquals(List.of("key_销售额"), match(metrics, "上个月的GMV是多少"));
    }

    @Test
    void matchesCaseInsensitive() {
        List<MetricInfoPo> metrics = List.of(metric("销售额", "GMV"));

        assertEquals(List.of("key_销售额"), match(metrics, "上个月的gmv多少"));
    }

    @Test
    void ignoresSingleCharacterAliases() {
        List<MetricInfoPo> metrics = List.of(metric("销售额", "额"));

        assertTrue(match(metrics, "账户余额还剩多少").isEmpty());
    }

    @Test
    void ranksLongerMatchFirst() {
        List<MetricInfoPo> metrics = List.of(metric("销售", null), metric("销售额", null));

        assertEquals(List.of("key_销售额"), match(metrics, "查一下销售额"));
    }

    @Test
    void returnsEmptyWhenNoTermAppears() {
        List<MetricInfoPo> metrics = List.of(metric("销售额", "GMV"));

        assertTrue(match(metrics, "华东区有多少家门店").isEmpty());
    }

    @Test
    void toleratesNullNameAndAliases() {
        List<MetricInfoPo> metrics = List.of(metric(null, null));

        assertTrue(match(metrics, "销售额").isEmpty());
    }

    private static MetricInfoPo metric(String name, String aliases) {
        MetricInfoPo metric = new MetricInfoPo();
        metric.setMetricKey("key_" + name);
        metric.setName(name);
        metric.setAliases(aliases);
        return metric;
    }

    private static List<String> match(List<MetricInfoPo> metrics, String hint) {
        String query = MetricAliasUtils.normalize(hint);
        var index = new LinkedHashMap<String, List<TermKey>>();
        MetricMatcher.collectTerms(index, metrics, query);
        var exact = MetricMatcher.exact(index, query);
        var hits = exact.isEmpty() ? MetricMatcher.phrases(index, query) : exact;
        return MetricMatcher.groupOutermost(MetricMatcher.outermost(hits)).candidates();
    }
}
