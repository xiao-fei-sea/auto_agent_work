package com.office.common.exception;

import com.office.common.result.ResultCode;

import lombok.Getter;

/**
 * 业务异常。
 *
 * <p>携带业务错误码，由全局异常处理器统一转换为 {@code Result} 返回，
 * 禁止在业务代码中 printStackTrace 后吞掉异常。</p>
 */
@Getter
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(ResultCode resultCode) {
        super(resultCode.getMessage());
        this.code = resultCode.getCode();
    }

    public BusinessException(ResultCode resultCode, String message) {
        super(message);
        this.code = resultCode.getCode();
    }

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }
}
