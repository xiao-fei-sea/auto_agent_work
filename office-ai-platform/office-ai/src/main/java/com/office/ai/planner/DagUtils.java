package com.office.ai.planner;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;

/**
 * 步骤依赖图工具（W4.4.1）。
 *
 * <p>计划中的步骤构成有向无环图（DAG）：依赖边由步骤指向其 dependsOn。
 * 本类提供图构建、循环检测、拓扑排序与下游集合计算，供计划校验与调度共用。</p>
 */
public final class DagUtils {

    private DagUtils() {
    }

    /** 构建依赖图：stepId → 依赖的 stepId 列表 */
    public static Map<String, List<String>> buildGraph(Collection<AgentStepPlan> steps) {
        Map<String, List<String>> graph = new LinkedHashMap<>();
        if (steps == null) {
            return graph;
        }
        for (AgentStepPlan step : steps) {
            if (step == null || step.getStepId() == null) {
                continue;
            }
            graph.put(step.getStepId(), step.getDependsOn() == null
                    ? List.of() : new ArrayList<>(step.getDependsOn()));
        }
        return graph;
    }

    /** 是否存在循环依赖 */
    public static boolean hasCycle(Map<String, List<String>> graph) {
        Map<String, Integer> colors = new HashMap<>();
        for (String node : graph.keySet()) {
            if (visit(node, graph, colors)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 拓扑排序：依赖在前、被依赖在后，同层保持计划中的原始顺序。
     *
     * @throws BusinessException 存在循环依赖（2003）
     */
    public static List<String> topologicalOrder(Collection<AgentStepPlan> steps) {
        Map<String, List<String>> graph = buildGraph(steps);
        Map<String, Integer> indegree = new LinkedHashMap<>();
        Map<String, Set<String>> reversed = new HashMap<>();
        for (String node : graph.keySet()) {
            indegree.put(node, 0);
            reversed.put(node, new LinkedHashSet<>());
        }
        for (Map.Entry<String, List<String>> entry : graph.entrySet()) {
            for (String dependency : entry.getValue()) {
                if (!graph.containsKey(dependency)) {
                    continue;
                }
                indegree.merge(entry.getKey(), 1, Integer::sum);
                reversed.get(dependency).add(entry.getKey());
            }
        }

        Deque<String> queue = new ArrayDeque<>();
        for (Map.Entry<String, Integer> entry : indegree.entrySet()) {
            if (entry.getValue() == 0) {
                queue.add(entry.getKey());
            }
        }
        List<String> order = new ArrayList<>();
        while (!queue.isEmpty()) {
            String node = queue.poll();
            order.add(node);
            for (String next : reversed.get(node)) {
                if (indegree.merge(next, -1, Integer::sum) == 0) {
                    queue.add(next);
                }
            }
        }
        if (order.size() != graph.size()) {
            throw new BusinessException(ResultCode.CIRCULAR_DEPENDENCY, "步骤依赖形成循环，无法确定执行顺序");
        }
        return order;
    }

    /** 下游集合：直接或间接依赖指定步骤的所有步骤 */
    public static Set<String> downstream(Map<String, List<String>> graph, String stepId) {
        Map<String, Set<String>> reversed = new HashMap<>();
        for (Map.Entry<String, List<String>> entry : graph.entrySet()) {
            for (String dependency : entry.getValue()) {
                reversed.computeIfAbsent(dependency, key -> new LinkedHashSet<>()).add(entry.getKey());
            }
        }
        Set<String> result = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(stepId);
        while (!queue.isEmpty()) {
            String current = queue.poll();
            for (String next : reversed.getOrDefault(current, Set.of())) {
                if (result.add(next)) {
                    queue.add(next);
                }
            }
        }
        return result;
    }

    /** 深度优先染色：0 未访问 1 访问中 2 已完成，返回 true 表示发现环 */
    private static boolean visit(String node, Map<String, List<String>> graph, Map<String, Integer> colors) {
        Integer color = colors.getOrDefault(node, 0);
        if (color == 1) {
            return true;
        }
        if (color == 2) {
            return false;
        }
        colors.put(node, 1);
        for (String next : graph.getOrDefault(node, List.of())) {
            if (visit(next, graph, colors)) {
                return true;
            }
        }
        colors.put(node, 2);
        return false;
    }
}
