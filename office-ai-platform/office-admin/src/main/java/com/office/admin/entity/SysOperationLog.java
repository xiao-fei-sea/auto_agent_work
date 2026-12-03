package com.office.admin.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 操作日志实体（sys_operation_log，W7.1.3）。
 */
@Data
@TableName("sys_operation_log")
public class SysOperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人 ID，取登录上下文，未登录为空 */
    private Long operatorId;

    private String module;

    private String operation;

    /** Java 方法签名，类名#方法名 */
    private String method;

    /** 请求方式 + 请求路径 */
    private String requestUrl;

    /** 请求参数，敏感字段已脱敏 */
    private String requestParams;

    /** 失败原因（成功时为空） */
    private String responseData;

    private String ip;

    /** 耗时（毫秒） */
    private Long duration;

    /** 0 失败 1 成功 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
