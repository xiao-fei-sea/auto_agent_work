package com.office.workflow.exception;

import org.flowable.common.engine.api.FlowableException;
import org.flowable.common.engine.api.FlowableObjectNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.office.common.result.Result;
import com.office.common.result.ResultCode;

/**
 * 工作流引擎异常处理（W7.1.5）。
 *
 * <p>Flowable 依赖只在工作流模块中引入，因此引擎异常在本模块单独兜底，
 * 避免公共模块为了一个异常类型反向依赖引擎；对外只返回友好提示，堆栈仅记录日志。</p>
 */
@RestControllerAdvice
public class WorkflowExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(WorkflowExceptionHandler.class);

    /** 流程实例/任务不存在 */
    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(FlowableObjectNotFoundException.class)
    public Result<Void> handleFlowableNotFound(FlowableObjectNotFoundException e) {
        log.warn("流程对象不存在：{}", e.getMessage());
        return Result.error(ResultCode.NOT_FOUND, "流程或任务不存在，可能已被处理");
    }

    /** 其他流程引擎异常 */
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    @ExceptionHandler(FlowableException.class)
    public Result<Void> handleFlowable(FlowableException e) {
        log.error("流程引擎异常：{}", e.getMessage(), e);
        return Result.error(ResultCode.SERVER_ERROR, "流程处理失败，请稍后重试");
    }
}
