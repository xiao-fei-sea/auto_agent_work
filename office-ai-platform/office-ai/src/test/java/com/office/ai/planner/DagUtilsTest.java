package com.office.ai.planner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.office.ai.agent.ExecutionStatus;
import com.office.common.exception.BusinessException;

/**
 * DAG 工具单元测试（W4.4.1 / W4.4.2）。
 *
 * <p>覆盖依赖图构建、循环检测、拓扑排序、下游集合、可执行步骤与阻塞步骤识别。</p>
 */
class DagUtilsTest {

    private AgentStepPlan step(String id, String... dependsOn) {
        AgentStepPlan step = new AgentStepPlan();
        step.setStepId(id);
        step.setAgent("TASK");
        step.setAction("QUERY_TASK");
        step.setDependsOn(new ArrayList<>(List.of(dependsOn)));
        return step;
    }

    private List<AgentStepPlan> sampleSteps() {
        return List.of(step("S1"), step("S2"), step("S3", "S1", "S2"), step("S4", "S3"));
    }

    @Test
    @DisplayName("依赖图与下游集合计算正确")
    void buildGraphAndDownstream() {
        List<AgentStepPlan> steps = sampleSteps();
        Map<String, List<String>> graph = DagUtils.buildGraph(steps);

        assertEquals(4, graph.size());
        assertEquals(List.of("S1", "S2"), graph.get("S3"));
        assertFalse(DagUtils.hasCycle(graph));
        assertEquals(Set.of("S3", "S4"), DagUtils.downstream(graph, "S1"));
        assertEquals(Set.of("S4"), DagUtils.downstream(graph, "S3"));
        assertTrue(DagUtils.downstream(graph, "S4").isEmpty());
    }

    @Test
    @DisplayName("拓扑排序保证依赖先于下游")
    void topologicalOrder() {
        List<String> order = DagUtils.topologicalOrder(sampleSteps());
        assertEquals(4, order.size());
        assertTrue(order.indexOf("S1") < order.indexOf("S3"));
        assertTrue(order.indexOf("S2") < order.indexOf("S3"));
        assertTrue(order.indexOf("S3") < order.indexOf("S4"));
    }

    @Test
    @DisplayName("循环依赖时拓扑排序抛 2003")
    void topologicalOrderRejectsCycle() {
        List<AgentStepPlan> steps = List.of(step("S1", "S2"), step("S2", "S1"));
        assertTrue(DagUtils.hasCycle(DagUtils.buildGraph(steps)));
        BusinessException e = assertThrows(BusinessException.class, () -> DagUtils.topologicalOrder(steps));
        assertEquals(2003, e.getCode());
    }

    @Test
    @DisplayName("可执行步骤：依赖全成功且自身待执行")
    void readySteps() {
        Map<String, ExecutionStatus> status = new LinkedHashMap<>();
        status.put("S1", ExecutionStatus.SUCCESS);
        status.put("S2", ExecutionStatus.SUCCESS);
        status.put("S3", ExecutionStatus.PENDING);
        status.put("S4", ExecutionStatus.PENDING);

        List<AgentStepPlan> ready = DagUtils.readySteps(sampleSteps(), status);
        assertEquals(1, ready.size());
        assertEquals("S3", ready.get(0).getStepId());

        status.put("S3", ExecutionStatus.SUCCESS);
        assertEquals("S4", DagUtils.readySteps(sampleSteps(), status).get(0).getStepId());
    }

    @Test
    @DisplayName("可执行步骤：依赖未完成时不返回")
    void readyStepsWaitsDependency() {
        Map<String, ExecutionStatus> status = new LinkedHashMap<>();
        status.put("S1", ExecutionStatus.SUCCESS);
        status.put("S2", ExecutionStatus.RUNNING);
        status.put("S3", ExecutionStatus.PENDING);

        List<AgentStepPlan> ready = DagUtils.readySteps(sampleSteps(), status);
        assertTrue(ready.isEmpty());
    }

    @Test
    @DisplayName("上游失败或跳过时下游步骤被阻塞")
    void blockedSteps() {
        Set<String> blocked = DagUtils.blockedSteps(sampleSteps(), Set.of("S2"));
        assertEquals(Set.of("S3"), blocked);

        Set<String> cascade = DagUtils.blockedSteps(sampleSteps(), Set.of("S2", "S3"));
        assertEquals(Set.of("S3", "S4"), cascade);
    }
}
