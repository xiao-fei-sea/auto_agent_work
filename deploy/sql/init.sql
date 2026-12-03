-- ============================================================================
-- 办公 AI 平台数据库初始化脚本（v1.0 定稿，W8.1.5）
-- 依据文档：docs/04-数据库设计.md（V1.0）
-- 执行方式：mysql -uroot -p < deploy/sql/init.sql
-- 说明：脚本可重复执行（CREATE IF NOT EXISTS / INSERT IGNORE）
-- 覆盖范围：业务表（用户/部门/角色/任务/日程/文件/审批）、AI 执行表、
--           操作日志、系统配置，以及初始角色、权限点、默认管理员
-- 注意：Flowable 的 ACT_* 表由引擎首次启动时自动创建（database-schema-update=true），
--       不在本脚本内；如需完全离线初始化，请先启动一次后端再执行备份恢复
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+08:00';

-- ----------------------------------------------------------------------------
-- 1. 建库
-- ----------------------------------------------------------------------------
CREATE DATABASE IF NOT EXISTS office_ai
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_general_ci;

USE office_ai;

-- ----------------------------------------------------------------------------
-- 2. 用户权限表（6 张）
-- ----------------------------------------------------------------------------

-- 2.1 用户表
CREATE TABLE IF NOT EXISTS sys_user (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    username    VARCHAR(50)  NOT NULL                COMMENT '用户名',
    password    VARCHAR(255) NOT NULL                COMMENT '加密密码（BCrypt）',
    real_name   VARCHAR(50)  DEFAULT NULL            COMMENT '姓名',
    phone       VARCHAR(20)  DEFAULT NULL            COMMENT '手机号',
    email       VARCHAR(100) DEFAULT NULL            COMMENT '邮箱',
    dept_id     BIGINT       DEFAULT NULL            COMMENT '所属部门',
    status      TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：0 禁用 1 启用',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 未删除 1 已删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username),
    KEY idx_dept_id (dept_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户表';

-- 2.2 部门表
CREATE TABLE IF NOT EXISTS sys_dept (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    dept_name   VARCHAR(100) NOT NULL                COMMENT '部门名称',
    parent_id   BIGINT       NOT NULL DEFAULT 0      COMMENT '上级部门，0 为根',
    leader_id   BIGINT       DEFAULT NULL            COMMENT '部门负责人',
    status      TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：0 禁用 1 启用',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_parent_id (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='部门表';

-- 2.3 角色表
CREATE TABLE IF NOT EXISTS sys_role (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    role_name   VARCHAR(50)  NOT NULL                COMMENT '角色名称',
    role_code   VARCHAR(50)  NOT NULL                COMMENT '角色编码',
    description VARCHAR(255) DEFAULT NULL            COMMENT '描述',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_code (role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='角色表';

-- 2.4 用户角色关联表
CREATE TABLE IF NOT EXISTS sys_user_role (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT   NOT NULL                COMMENT '用户 ID',
    role_id     BIGINT   NOT NULL                COMMENT '角色 ID',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT  NOT NULL DEFAULT 0       COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_role (user_id, role_id),
    KEY idx_role_id (role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户角色关联表';

-- 2.5 权限点表
CREATE TABLE IF NOT EXISTS sys_permission (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    permission_name VARCHAR(50)  NOT NULL                COMMENT '权限名称',
    permission_code VARCHAR(100) NOT NULL                COMMENT '权限编码，如 task:create',
    parent_id       BIGINT       NOT NULL DEFAULT 0      COMMENT '父权限 ID，0 为根',
    permission_type TINYINT      NOT NULL DEFAULT 2      COMMENT '类型：0 目录 1 菜单 2 按钮',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_permission_code (permission_code),
    KEY idx_parent_id (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='权限点表';

-- 2.6 角色权限关联表
CREATE TABLE IF NOT EXISTS sys_role_permission (
    id            BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
    role_id       BIGINT   NOT NULL                COMMENT '角色 ID',
    permission_id BIGINT   NOT NULL                COMMENT '权限点 ID',
    create_time   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted       TINYINT  NOT NULL DEFAULT 0       COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_permission (role_id, permission_id),
    KEY idx_permission_id (permission_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='角色权限关联表';

-- ----------------------------------------------------------------------------
-- 3. 任务管理表（3 张）
-- ----------------------------------------------------------------------------

-- 3.1 任务信息表
CREATE TABLE IF NOT EXISTS task_info (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_no            VARCHAR(50)  NOT NULL                COMMENT '任务编号',
    title              VARCHAR(200) NOT NULL                COMMENT '任务标题',
    description        TEXT                                COMMENT '任务描述',
    creator_id         BIGINT       DEFAULT NULL            COMMENT '创建人',
    assignee_id        BIGINT       DEFAULT NULL            COMMENT '负责人',
    dept_id            BIGINT       DEFAULT NULL            COMMENT '所属部门',
    priority           TINYINT      NOT NULL DEFAULT 1      COMMENT '优先级：0 低 1 中 2 高',
    status             TINYINT      NOT NULL DEFAULT 0      COMMENT '状态：0 待开始 1 进行中 2 已完成 3 已取消',
    progress           INT          NOT NULL DEFAULT 0      COMMENT '完成进度 0-100',
    start_time         DATETIME     DEFAULT NULL            COMMENT '开始时间',
    deadline           DATETIME     DEFAULT NULL            COMMENT '截止时间',
    source_type        TINYINT      NOT NULL DEFAULT 0      COMMENT '创建来源：0 人工创建 1 AI 创建',
    agent_execution_id BIGINT       DEFAULT NULL            COMMENT '关联 Agent 执行记录',
    create_time        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted            TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_task_no (task_no),
    KEY idx_assignee_status (assignee_id, status),
    KEY idx_dept_status (dept_id, status),
    KEY idx_agent_execution_id (agent_execution_id),
    KEY idx_deadline (deadline)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='任务信息表';

-- 3.2 任务操作记录表
CREATE TABLE IF NOT EXISTS task_record (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_id        BIGINT       NOT NULL                COMMENT '任务 ID',
    operator_id    BIGINT       DEFAULT NULL            COMMENT '操作人',
    operation_type VARCHAR(50)  DEFAULT NULL            COMMENT '操作类型',
    old_value      TEXT                                COMMENT '原始值',
    new_value      TEXT                                COMMENT '修改后的值',
    operation_time DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted        TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_task_id (task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='任务操作记录表';

-- 3.3 任务评论表
CREATE TABLE IF NOT EXISTS task_comment (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_id     BIGINT       NOT NULL                COMMENT '任务 ID',
    user_id     BIGINT       DEFAULT NULL            COMMENT '评论人',
    content     VARCHAR(500) NOT NULL                COMMENT '评论内容',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_task_id (task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='任务评论表';

-- ----------------------------------------------------------------------------
-- 4. 日程管理表（2 张）
-- ----------------------------------------------------------------------------

-- 4.1 日程表
CREATE TABLE IF NOT EXISTS schedule_info (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    title              VARCHAR(200) NOT NULL                COMMENT '日程标题',
    content            TEXT                                COMMENT '日程内容',
    creator_id         BIGINT       DEFAULT NULL            COMMENT '创建人',
    start_time         DATETIME     NOT NULL                COMMENT '开始时间',
    end_time           DATETIME     NOT NULL                COMMENT '结束时间',
    location           VARCHAR(255) DEFAULT NULL            COMMENT '地点',
    schedule_type      TINYINT      NOT NULL DEFAULT 0      COMMENT '类型：0 普通 1 会议',
    status             TINYINT      NOT NULL DEFAULT 0      COMMENT '状态：0 正常 1 已取消 2 已完成',
    agent_execution_id BIGINT       DEFAULT NULL            COMMENT 'Agent 执行记录',
    create_time        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted            TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_creator_id (creator_id),
    KEY idx_start_time (start_time),
    KEY idx_agent_execution_id (agent_execution_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='日程表';

-- 4.2 日程参与人表
CREATE TABLE IF NOT EXISTS schedule_member (
    id               BIGINT  NOT NULL AUTO_INCREMENT COMMENT '主键',
    schedule_id      BIGINT  NOT NULL                COMMENT '日程 ID',
    user_id          BIGINT  NOT NULL                COMMENT '参与人员',
    attendance_status TINYINT NOT NULL DEFAULT 0     COMMENT '参与状态：0 未响应 1 参加 2 不参加',
    create_time      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted          TINYINT NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_schedule_user (schedule_id, user_id),
    KEY idx_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='日程参与人表';

-- ----------------------------------------------------------------------------
-- 5. 文件管理表（1 张）
-- ----------------------------------------------------------------------------

-- 5.1 文件表
CREATE TABLE IF NOT EXISTS file_info (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    file_name     VARCHAR(255) NOT NULL                COMMENT '文件名',
    original_name VARCHAR(255) DEFAULT NULL            COMMENT '原始文件名',
    file_path     VARCHAR(500) NOT NULL                COMMENT '存储路径',
    file_size     BIGINT       DEFAULT NULL            COMMENT '文件大小（字节）',
    file_ext      VARCHAR(20)  DEFAULT NULL            COMMENT '扩展名',
    category_id   BIGINT       DEFAULT NULL            COMMENT '分类 ID',
    uploader_id   BIGINT       DEFAULT NULL            COMMENT '上传人',
    remark        VARCHAR(255) DEFAULT NULL            COMMENT '备注',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted       TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_uploader_id (uploader_id),
    KEY idx_category_id (category_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='文件表';

-- ----------------------------------------------------------------------------
-- 6. 工作流表（1 张）
-- ----------------------------------------------------------------------------

-- 6.1 审批记录表
CREATE TABLE IF NOT EXISTS approval_record (
    id                    BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    approval_no           VARCHAR(50)  NOT NULL                COMMENT '审批编号',
    process_type          VARCHAR(30)  NOT NULL                COMMENT '流程类型：TASK / LEAVE / FILE_PUBLISH',
    process_instance_id   VARCHAR(64)  DEFAULT NULL            COMMENT 'Flowable 流程实例 ID',
    title                 VARCHAR(200) NOT NULL                COMMENT '申请标题',
    content               TEXT                                COMMENT '申请内容',
    form_data             JSON                                COMMENT '流程表单数据',
    applicant_id          BIGINT       DEFAULT NULL            COMMENT '申请人',
    current_approver_id   BIGINT       DEFAULT NULL            COMMENT '当前审批人',
    status                VARCHAR(30)  NOT NULL DEFAULT 'RUNNING' COMMENT '状态：RUNNING / APPROVED / REJECTED / CANCELLED',
    result                TEXT                                COMMENT '审批结果说明',
    apply_time            DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '申请时间',
    finish_time           DATETIME     DEFAULT NULL            COMMENT '完成时间',
    create_time           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted               TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_approval_no (approval_no),
    KEY idx_process_instance_id (process_instance_id),
    KEY idx_applicant_id (applicant_id),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='审批记录表';

-- ----------------------------------------------------------------------------
-- 7. Agent 核心数据表（6 张，AI 模块核心）
-- ----------------------------------------------------------------------------

-- 7.1 Agent 会话表
CREATE TABLE IF NOT EXISTS agent_session (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    session_no    VARCHAR(64)  NOT NULL                COMMENT '会话编号',
    user_id       BIGINT       NOT NULL                COMMENT '用户 ID',
    session_title VARCHAR(200) DEFAULT NULL            COMMENT '会话标题',
    model_name    VARCHAR(100) DEFAULT NULL            COMMENT '模型名称',
    status        TINYINT      NOT NULL DEFAULT 0      COMMENT '状态：0 正常 1 已删除',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted       TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_session_no (session_no),
    KEY idx_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='Agent 会话表';

-- 7.2 对话记录表
CREATE TABLE IF NOT EXISTS agent_message (
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    session_id  BIGINT      NOT NULL                COMMENT '会话 ID',
    role        VARCHAR(30) DEFAULT NULL            COMMENT '角色：USER / ASSISTANT / SYSTEM',
    content     LONGTEXT                            COMMENT '消息内容',
    token_count INT         DEFAULT NULL            COMMENT 'Token 数量',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT     NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_session_id (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='Agent 对话记录表';

-- 7.3 Agent 执行主表
CREATE TABLE IF NOT EXISTS agent_execution (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    execution_no   VARCHAR(64)  NOT NULL                COMMENT '执行编号',
    session_id     BIGINT       DEFAULT NULL            COMMENT '会话 ID',
    user_id        BIGINT       NOT NULL                COMMENT '用户 ID',
    user_request   TEXT                                COMMENT '用户原始需求',
    execution_plan JSON                                COMMENT '执行计划（Planner 输出）',
    status         VARCHAR(30)  NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING / RUNNING / WAITING_CONFIRM / SUCCESS / FAILED / CANCELLED',
    total_steps    INT          NOT NULL DEFAULT 0      COMMENT '总步骤数',
    success_steps  INT          NOT NULL DEFAULT 0      COMMENT '成功步骤数',
    failed_steps   INT          NOT NULL DEFAULT 0      COMMENT '失败步骤数',
    start_time     DATETIME     DEFAULT NULL            COMMENT '开始时间',
    end_time       DATETIME     DEFAULT NULL            COMMENT '结束时间',
    final_result   LONGTEXT                            COMMENT '最终结果',
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted        TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_execution_no (execution_no),
    KEY idx_session_id (session_id),
    KEY idx_user_status (user_id, status),
    KEY idx_start_time (start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='Agent 执行主表';

-- 7.4 Agent 步骤执行表
CREATE TABLE IF NOT EXISTS agent_step (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    execution_id    BIGINT       NOT NULL                COMMENT '执行主表 ID',
    step_no         INT          DEFAULT NULL            COMMENT '步骤序号',
    step_code       VARCHAR(50)  DEFAULT NULL            COMMENT '步骤编码，如 S1、S2',
    agent_type      VARCHAR(50)  DEFAULT NULL            COMMENT 'Agent 类型：TASK / CALENDAR / FILE / NOTIFICATION / REVIEWER',
    action_type     VARCHAR(50)  DEFAULT NULL            COMMENT '操作类型，如 CREATE_TASK、CREATE_MEETING',
    description     TEXT                                COMMENT '执行描述',
    depends_on      JSON                                COMMENT '依赖步骤，如 ["S1","S2"]',
    input_data      JSON                                COMMENT '输入数据',
    output_data     JSON                                COMMENT '输出数据',
    status          VARCHAR(30)  NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING / RUNNING / WAITING_CONFIRM / SUCCESS / FAILED / RETRYING / CANCELLED / SKIPPED',
    retry_count     INT          NOT NULL DEFAULT 0      COMMENT '重试次数',
    idempotent_key  VARCHAR(100) DEFAULT NULL            COMMENT '幂等键，防止重复执行',
    start_time      DATETIME     DEFAULT NULL            COMMENT '开始时间',
    end_time        DATETIME     DEFAULT NULL            COMMENT '结束时间',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_idempotent_key (idempotent_key),
    UNIQUE KEY uk_step_code (execution_id, step_code),
    KEY idx_execution_id (execution_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='Agent 步骤执行表';

-- 7.5 工具调用记录表
CREATE TABLE IF NOT EXISTS agent_tool_call (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    execution_id   BIGINT       NOT NULL                COMMENT '执行编号',
    step_id        BIGINT       DEFAULT NULL            COMMENT '步骤 ID',
    agent_type     VARCHAR(50)  DEFAULT NULL            COMMENT '调用 Agent',
    tool_name      VARCHAR(100) NOT NULL                COMMENT '工具名称',
    request_params JSON                                COMMENT '调用参数',
    response_data  JSON                                COMMENT '返回数据',
    status         VARCHAR(30)  DEFAULT NULL            COMMENT '调用状态：SUCCESS / FAILED / TIMEOUT',
    duration       BIGINT       DEFAULT NULL            COMMENT '执行耗时（毫秒）',
    error_message  TEXT                                COMMENT '错误信息',
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '调用时间',
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted        TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_execution_id (execution_id),
    KEY idx_step_id (step_id),
    KEY idx_tool_name (tool_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='Agent 工具调用记录表';

-- 7.6 人工确认表
CREATE TABLE IF NOT EXISTS agent_confirmation (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    execution_id    BIGINT       NOT NULL                COMMENT '执行 ID',
    step_id         BIGINT       NOT NULL                COMMENT '步骤 ID',
    user_id         BIGINT       DEFAULT NULL            COMMENT '发起用户',
    confirm_type    VARCHAR(30)  DEFAULT NULL            COMMENT '确认类型：SEND_NOTIFICATION / DELETE_FILE / CANCEL_SCHEDULE',
    confirm_content TEXT                                COMMENT '待确认内容',
    confirm_status  VARCHAR(30)  NOT NULL DEFAULT 'WAITING' COMMENT '状态：WAITING / CONFIRMED / REJECTED / TIMEOUT',
    handler_id      BIGINT       DEFAULT NULL            COMMENT '处理人 ID',
    handle_time     DATETIME     DEFAULT NULL            COMMENT '处理时间',
    remark          VARCHAR(500) DEFAULT NULL            COMMENT '处理备注',
    expire_time     DATETIME     DEFAULT NULL            COMMENT '超时时间（超时保持待确认，不擅自执行）',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_execution_id (execution_id),
    KEY idx_confirm_status (confirm_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='Agent 人工确认表';

-- ----------------------------------------------------------------------------
-- 8. 消息通知表（1 张）
-- ----------------------------------------------------------------------------

-- 8.1 通知表
CREATE TABLE IF NOT EXISTS notification (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    receiver_id BIGINT       NOT NULL                COMMENT '接收人',
    sender_id   BIGINT       NOT NULL DEFAULT 0      COMMENT '发送人，0 表示系统发送',
    title       VARCHAR(200) DEFAULT NULL            COMMENT '通知标题',
    content     TEXT                                COMMENT '通知内容',
    notify_type VARCHAR(30)  DEFAULT NULL            COMMENT '通知类型：TASK / SCHEDULE / APPROVAL / SYSTEM',
    ref_id      BIGINT       DEFAULT NULL            COMMENT '关联业务 ID',
    is_read     TINYINT      NOT NULL DEFAULT 0      COMMENT '是否已读：0 未读 1 已读',
    send_source TINYINT      NOT NULL DEFAULT 0      COMMENT '发送来源：0 人工 1 Agent 自动',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_receiver_read (receiver_id, is_read)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='通知表';

-- ----------------------------------------------------------------------------
-- 9. 系统配置表（2 张）
-- ----------------------------------------------------------------------------

-- 9.1 系统配置表
CREATE TABLE IF NOT EXISTS sys_config (
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    config_key   VARCHAR(100) NOT NULL                COMMENT '配置键',
    config_value VARCHAR(500) DEFAULT NULL            COMMENT '配置值',
    description  VARCHAR(255) DEFAULT NULL            COMMENT '描述',
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted      TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_config_key (config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='系统配置表';

-- 9.2 操作日志表
CREATE TABLE IF NOT EXISTS sys_operation_log (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    operator_id    BIGINT       DEFAULT NULL            COMMENT '操作人',
    module         VARCHAR(50)  DEFAULT NULL            COMMENT '操作模块',
    operation      VARCHAR(100) DEFAULT NULL            COMMENT '操作描述',
    method         VARCHAR(255) DEFAULT NULL            COMMENT '请求方法',
    request_url    VARCHAR(500) DEFAULT NULL            COMMENT '请求 URL',
    request_params TEXT                                COMMENT '请求参数（敏感字段脱敏）',
    response_data  TEXT                                COMMENT '响应结果',
    ip             VARCHAR(50)  DEFAULT NULL            COMMENT '操作 IP',
    duration       BIGINT       DEFAULT NULL            COMMENT '耗时（毫秒）',
    status         TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：0 失败 1 成功',
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted        TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_operator_id (operator_id),
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='操作日志表';

-- ============================================================================
-- 10. 初始数据
-- ============================================================================

-- 10.1 初始部门（id=1 根部门）
INSERT IGNORE INTO sys_dept (id, dept_name, parent_id, status) VALUES
(1, '总公司', 0, 1);

-- 10.2 初始角色
INSERT IGNORE INTO sys_role (id, role_name, role_code, description) VALUES
(1, '超级管理员', 'SUPER_ADMIN', '系统全部权限'),
(2, '部门管理人员', 'DEPT_MANAGER', '部门任务与审批权限'),
(3, '普通员工', 'EMPLOYEE', '基础办公与 AI 助手权限');

-- 10.3 权限点（目录 + 按钮/接口）
INSERT IGNORE INTO sys_permission (id, permission_name, permission_code, parent_id, permission_type) VALUES
-- 用户管理
(10,  '用户管理',   'user',            0,  1),
(11,  '用户查询',   'user:list',       10, 2),
(12,  '用户新增',   'user:create',     10, 2),
(13,  '用户修改',   'user:update',     10, 2),
(14,  '用户删除',   'user:delete',     10, 2),
-- 部门管理
(20,  '部门管理',   'dept',            0,  1),
(21,  '部门查询',   'dept:list',       20, 2),
(22,  '部门新增',   'dept:create',     20, 2),
(23,  '部门修改',   'dept:update',     20, 2),
(24,  '部门删除',   'dept:delete',     20, 2),
-- 角色权限
(30,  '角色权限',   'role',            0,  1),
(31,  '角色查询',   'role:list',       30, 2),
(32,  '角色新增',   'role:create',     30, 2),
(33,  '角色修改',   'role:update',     30, 2),
(34,  '权限分配',   'role:assign',     30, 2),
-- 任务管理
(40,  '任务管理',   'task',            0,  1),
(41,  '任务查询',   'task:list',       40, 2),
(42,  '任务创建',   'task:create',     40, 2),
(43,  '任务修改',   'task:update',     40, 2),
(44,  '任务删除',   'task:delete',     40, 2),
(45,  '任务分配',   'task:assign',     40, 2),
(46,  '任务评论',   'task:comment',    40, 2),
-- 日程管理
(50,  '日程管理',   'schedule',        0,  1),
(51,  '日程查询',   'schedule:list',   50, 2),
(52,  '日程创建',   'schedule:create', 50, 2),
(53,  '日程修改',   'schedule:update', 50, 2),
(54,  '日程删除',   'schedule:delete', 50, 2),
-- 文件管理
(60,  '文件管理',   'file',            0,  1),
(61,  '文件查询',   'file:list',       60, 2),
(62,  '文件上传',   'file:upload',     60, 2),
(63,  '文件下载',   'file:download',   60, 2),
(64,  '文件删除',   'file:delete',     60, 2),
-- AI 助手
(70,  'AI 助手',    'agent',           0,  1),
(71,  'Agent 执行', 'agent:execute',   70, 2),
(72,  '执行确认',   'agent:confirm',   70, 2),
(73,  '执行取消',   'agent:cancel',    70, 2),
-- 工作流审批
(80,  '工作流审批', 'approval',        0,  1),
(81,  '提交申请',   'approval:submit', 80, 2),
(82,  '审批查询',   'approval:list',   80, 2),
(83,  '待我审批',   'approval:todo',   80, 2),
(84,  '审批处理',   'approval:handle', 80, 2),
-- 数据统计
(90,  '数据统计',   'stats',           0,  1),
(91,  '统计查看',   'stats:view',      90, 2),
-- 系统管理
(100, '系统管理',   'system',          0,  1),
(101, '日志查询',   'log:list',        100, 2),
(102, '配置查询',   'config:list',     100, 2),
(103, '配置修改',   'config:update',   100, 2),
(104, 'Agent 配置', 'agent:config',    100, 2);

-- 10.4 角色权限分配
-- 超级管理员：全部权限
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT 1, id FROM sys_permission WHERE deleted = 0;

-- 部门管理人员：业务管理 + 审批 + 统计 + 查询类
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT 2, id FROM sys_permission
WHERE id IN (11, 21, 31,
             41, 42, 43, 44, 45, 46,
             51, 52, 53, 54,
             61, 62, 63, 64,
             71, 72, 73,
             81, 82, 83, 84,
             91, 101);

-- 普通员工：基础办公 + AI 助手 + 提交申请
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT 3, id FROM sys_permission
WHERE id IN (41, 42, 43, 46,
             51, 52, 53,
             61, 62, 63,
             71, 72, 73,
             81, 82);

-- 10.5 默认管理员（admin / 123456，BCrypt 加密）
INSERT IGNORE INTO sys_user (id, username, password, real_name, dept_id, status) VALUES
(1, 'admin', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', '超级管理员', 1, 1);

INSERT IGNORE INTO sys_user_role (user_id, role_id) VALUES (1, 1);

-- 10.6 系统配置项
INSERT IGNORE INTO sys_config (config_key, config_value, description) VALUES
('agent.max.retry',     '3',      'Agent 步骤最大重试次数'),
('agent.tool.timeout',  '30000',  '工具调用超时时间（毫秒）'),
('agent.max.steps',     '20',     '单次任务最大执行步骤数');
