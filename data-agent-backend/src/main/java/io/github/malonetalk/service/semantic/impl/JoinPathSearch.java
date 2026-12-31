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
package io.github.malonetalk.service.semantic.impl;

import io.github.malonetalk.model.bo.JoinPathResultBo.JoinStep;
import io.github.malonetalk.model.bo.JoinPathResultBo.SearchResult;
import io.github.malonetalk.service.semantic.JoinPathService;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** 有界广度优先搜索及候选路径合并；只处理授权后的图，预算和截断状态每次调用独立。 */
final class JoinPathSearch {
    private static final int MAX_CANDIDATES = 3;
    private static final int MAX_PATHS_PER_TARGET = 32;
    private static final int MAX_COMBINATIONS = 1000;
    private static final int MAX_EXPANSIONS = 10000;

    private JoinPathSearch() {}

    static SearchResult search(
            Integer base,
            Set<Integer> targets,
            Map<Integer, List<JoinStep>> graph,
            Set<JoinStep> allowed) {
        graph.values()
                .forEach(
                        edges ->
                                edges.sort(
                                        Comparator.<JoinStep, Boolean>comparing(
                                                        step -> !allowed.contains(step))
                                                .thenComparing(JoinStep::relationId)));
        var budget = new Budget();
        var order =
                Comparator.<List<JoinStep>, Boolean>comparing(plan -> !allowed.containsAll(plan))
                        .thenComparingInt(List::size)
                        .thenComparing(JoinPathSearch::key);
        List<List<JoinStep>> plans = List.of(List.of());
        for (Integer target : targets) {
            if (plans.stream().allMatch(plan -> covers(plan, target))) continue;
            var paths = paths(base, target, graph, budget);
            paths.sort(order);
            plans = combine(plans, paths, target, budget, order);
            if (plans.isEmpty()) break;
        }
        if (plans.size() > MAX_CANDIDATES) budget.truncated = true;
        return new SearchResult(
                plans.stream().sorted(order).limit(MAX_CANDIDATES).toList(), budget.truncated);
    }

    private static List<List<JoinStep>> paths(
            Integer base, Integer target, Map<Integer, List<JoinStep>> graph, Budget budget) {
        var queue = new ArrayDeque<List<JoinStep>>();
        queue.add(List.of());
        List<List<JoinStep>> found = new ArrayList<>();
        while (!queue.isEmpty()) {
            var path = queue.removeFirst();
            Integer current = path.isEmpty() ? base : path.get(path.size() - 1).toTableId();
            if (current.equals(target)) {
                found.add(path);
                if (found.size() == MAX_PATHS_PER_TARGET) {
                    budget.truncated |= !queue.isEmpty();
                    break;
                }
                continue;
            }
            for (JoinStep edge : graph.getOrDefault(current, List.of())) {
                if (!budget.expand()) return found;
                if (edge.toTableId().equals(base)
                        || path.stream()
                                .anyMatch(step -> step.toTableId().equals(edge.toTableId())))
                    continue;
                if (path.size() == JoinPathService.MAX_HOPS) {
                    budget.truncated = true;
                    continue;
                }
                var next = new ArrayList<>(path);
                next.add(edge);
                queue.addLast(List.copyOf(next));
            }
        }
        return found;
    }

    private static List<List<JoinStep>> combine(
            List<List<JoinStep>> plans,
            List<List<JoinStep>> paths,
            Integer target,
            Budget budget,
            Comparator<List<JoinStep>> order) {
        Map<String, List<JoinStep>> combined = new LinkedHashMap<>();
        plans.stream()
                .filter(plan -> covers(plan, target))
                .forEach(plan -> combined.put(key(plan), plan));
        int attempts = 0;
        for (var plan : plans) {
            if (covers(plan, target)) continue;
            for (var path : paths) {
                if (++attempts > MAX_COMBINATIONS) {
                    budget.truncated = true;
                    return combined.values().stream().sorted(order).toList();
                }
                merge(plan, path).ifPresent(result -> combined.putIfAbsent(key(result), result));
            }
        }
        return combined.values().stream().sorted(order).toList();
    }

    private static boolean covers(List<JoinStep> plan, Integer target) {
        return plan.stream().anyMatch(step -> step.toTableId().equals(target));
    }

    private static Optional<List<JoinStep>> merge(List<JoinStep> plan, List<JoinStep> path) {
        Map<Integer, JoinStep> parents = new HashMap<>();
        plan.forEach(step -> parents.put(step.toTableId(), step));
        List<JoinStep> merged = new ArrayList<>(plan);
        for (var step : path) {
            var existing = Optional.ofNullable(parents.get(step.toTableId()));
            if (existing.isPresent()) {
                if (!existing.get().equals(step)) return Optional.empty();
            } else {
                parents.put(step.toTableId(), step);
                merged.add(step);
            }
        }
        return Optional.of(List.copyOf(merged));
    }

    private static String key(List<JoinStep> plan) {
        return plan.stream()
                .map(step -> step.relationId() + ":" + step.fromTableId())
                .sorted()
                .collect(Collectors.joining(","));
    }

    private static class Budget {
        private int expansions;
        private boolean truncated;

        boolean expand() {
            if (++expansions <= MAX_EXPANSIONS) return true;
            truncated = true;
            return false;
        }
    }
}
