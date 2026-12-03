package com.office.ai.service;

import java.util.List;

import com.office.ai.entity.AgentConfirmation;
import com.office.ai.entity.AgentExecution;
import com.office.ai.entity.AgentStep;

/**
 * 人工确认服务（W5.5.1）。
 *
 * <p>敏感动作执行前写入 WAITING 记录，由发起人在确认接口中处理：
 * 确认后继续执行，拒绝则取消该步骤与后续下游步骤。</p>
 */
public interface ConfirmationService {

    /** 状态：待确认 */
    String STATUS_WAITING = "WAITING";

    /** 状态：已确认 */
    String STATUS_CONFIRMED = "CONFIRMED";

    /** 状态：已拒绝 */
    String STATUS_REJECTED = "REJECTED";

    /**
     * 为敏感步骤创建待确认记录。
     *
     * @param execution   执行主表记录
     * @param step        步骤实体
     * @param confirmType 确认类型（SEND_NOTIFICATION / CANCEL_SCHEDULE / DELETE_FILE）
     * @param content     待确认内容，展示给发起人
     * @return 已落库的确认记录
     */
    AgentConfirmation createWaiting(AgentExecution execution, AgentStep step, String confirmType, String content);

    /** 查询某次执行下待处理的确认记录，无记录返回 null */
    AgentConfirmation findWaiting(Long executionId);

    /** 查询某次执行下全部确认记录，按创建时间升序 */
    List<AgentConfirmation> listByExecution(Long executionId);

    /** 查询某个步骤的待确认记录，无记录返回 null */
    AgentConfirmation findWaitingByStep(Long stepId);

    /**
     * 处理确认记录：CAS 仅允许 WAITING → 目标状态，防止重复处理。
     *
     * @param id        确认记录 ID
     * @param status    CONFIRMED / REJECTED
     * @param handlerId 处理人
     * @param remark    处理备注
     * @return 是否处理成功，false 表示已被他人处理
     */
    boolean handle(Long id, String status, Long handlerId, String remark);
}
