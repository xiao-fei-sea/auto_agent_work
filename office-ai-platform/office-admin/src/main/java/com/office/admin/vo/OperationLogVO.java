package com.office.admin.vo;

import lombok.Data;

/**
 * 操作日志列表项（W7.1.4）。
 */
@Data
public class OperationLogVO {

    private Long id;

    private Long operatorId;

    /** 操作人姓名，缺省回退用户名 */
    private String operatorName;

    private String module;

    private String operation;

    private String method;

    private String requestUrl;

    /** 脱敏后的请求参数 */
    private String requestParams;

    /** 失败原因，成功时为空 */
    private String responseData;

    private String ip;

    /** 耗时（毫秒） */
    private Long duration;

    /** 0 失败 1 成功 */
    private Integer status;

    private String createTime;
}
