package com.office.ai.agent;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;

/**
 * Agent 执行状态机（W4.1.4）。
 *
 * <p>合法流转：</p>
 * <pre>
 * PENDING         -> RUNNING / CANCELLED / SKIPPED
 * RUNNING         -> SUCCESS / FAILED / WAITING_CONFIRM / CANCELLED
 * FAILED          -> RETRYING / SKIPPED
 * RETRYING        -> RUNNING / FAILED
 * WAITING_CONFIRM -> RUNNING / CANCELLED
 * SUCCESS / CANCELLED / SKIPPED 为终态
 * </pre>
 *
 * <p>非法流转一律拒绝，防止并发或程序缺陷把已结束的执行改回运行态。</p>
 */
public final class AgentStateMachine {

    private static final Map<ExecutionStatus, Set<ExecutionStatus>> TRANSITIONS =
            new EnumMap<>(ExecutionStatus.class);

    static {
        TRANSITIONS.put(ExecutionStatus.PENDING,
                EnumSet.of(ExecutionStatus.RUNNING, ExecutionStatus.CANCELLED, ExecutionStatus.SKIPPED));
        TRANSITIONS.put(ExecutionStatus.RUNNING,
                EnumSet.of(ExecutionStatus.SUCCESS, ExecutionStatus.FAILED,
                        ExecutionStatus.WAITING_CONFIRM, ExecutionStatus.CANCELLED));
        TRANSITIONS.put(ExecutionStatus.FAILED,
                EnumSet.of(ExecutionStatus.RETRYING, ExecutionStatus.SKIPPED));
        TRANSITIONS.put(ExecutionStatus.RETRYING,
                EnumSet.of(ExecutionStatus.RUNNING, ExecutionStatus.FAILED));
        TRANSITIONS.put(ExecutionStatus.WAITING_CONFIRM,
                EnumSet.of(ExecutionStatus.RUNNING, ExecutionStatus.CANCELLED));
        TRANSITIONS.put(ExecutionStatus.SUCCESS, EnumSet.noneOf(ExecutionStatus.class));
        TRANSITIONS.put(ExecutionStatus.CANCELLED, EnumSet.noneOf(ExecutionStatus.class));
        TRANSITIONS.put(ExecutionStatus.SKIPPED, EnumSet.noneOf(ExecutionStatus.class));
    }

    private AgentStateMachine() {
    }

    /** 判断流转是否合法 */
    public static boolean canTransit(String from, String to) {
        return canTransit(ExecutionStatus.of(from), ExecutionStatus.of(to));
    }

    public static boolean canTransit(ExecutionStatus from, ExecutionStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    /**
     * 校验流转并返回目标状态。
     *
     * @throws BusinessException 流转非法或状态值未知
     */
    public static ExecutionStatus transit(String from, String to) {
        ExecutionStatus source = ExecutionStatus.of(from);
        ExecutionStatus target = ExecutionStatus.of(to);
        if (source == null) {
            throw new BusinessException(ResultCode.SERVER_ERROR, "未知的当前状态：" + from);
        }
        if (target == null) {
            throw new BusinessException(ResultCode.SERVER_ERROR, "未知的目标状态：" + to);
        }
        if (!canTransit(source, target)) {
            throw new BusinessException(ResultCode.SERVER_ERROR,
                    "非法状态流转：" + source + " -> " + target);
        }
        return target;
    }
}
