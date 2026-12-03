# **基于 SpringBoot + Vue + 多 Agent 协同的智能任务协同与自动化办公平台——完整毕业设计方案**

本项目建议定位为一个具有实际业务执行能力的 **AI 智能办公协同平台**，而不是简单地在传统 OA 系统中增加一个 AI 聊天窗口。

项目名称：

**《基于 SpringBoot + Vue 的多智能体协同办公任务管理与自动化执行平台的设计与实现》**

英文名称：

*Design and Implementation of an Intelligent Office Collaboration and Task Automation Platform Based on Multi-Agent Architecture*

我建议采用以下总体思路：

- 普通办公功能：提供完整的 OA 业务能力。
- AI 助手功能：理解用户自然语言，生成办公任务。
- 多 Agent 协同：由不同职责的 Agent 分工完成复杂办公任务。
- 工作流引擎：负责审批和流程管理。
- 异步任务系统：负责执行耗时操作。
- 实时通信：向用户展示 Agent 的执行过程。

核心原则是：**AI 负责理解、规划和决策，Spring Boot 负责业务执行，工作流引擎负责流程控制。**

# **一、项目总体定位与功能边界**

## **1.1 项目建设目标**

系统主要解决传统办公系统中的五类问题：

1. 任务创建依赖人工填写，操作繁琐。
2. 多部门任务协作需要反复沟通。
3. 日程、文件、任务信息相互独立。
4. 重复性办公操作占用大量时间。
5. 管理人员难以实时掌握团队工作情况。

通过引入多 Agent 架构，实现以下效果：

![Multi-Agent Systems — Agent Coordination, Decision Runtime & Runtime OS — Chinoba](https://images.openai.com/static-rsc-4/eDifvdyPbDFgkpkK1rqV2qrcnCjDCK860qOmIpbjlw9V-3F7uU5KIj13zlaDiVzKKeBkqhlBuu6BLLhUHMQrNklE41A1e4Cp3tTS0l8bKIaUIPIqsb3pnLX6iMR8H8w02lS8XBjLPLGYu_egimhEO5fM4_OedWb7VA6ntABV3XJwyq8MA8FaIAz7DGx1Odol?purpose=fullsize)

例如，用户输入：

> 帮我组织一次下周的项目需求评审会议，邀请开发部张三、产品部李四参加，提前整理项目需求文档，创建会议日程，并给参与人员发送通知。

系统可以自动完成：

1. Planner Agent 分析用户需求。
2. Task Agent 创建需求整理任务。
3. File Agent 查询项目需求文档。
4. Calendar Agent 创建会议日程。
5. Notification Agent 发送会议通知。
6. Reviewer Agent 检查执行结果。
7. Coordinator 汇总执行结果并反馈用户。

这里需要注意：涉及真实发送通知、修改数据、创建会议等操作时，应进行权限校验；必要时要求用户确认后再执行。

## **1.2 项目开发范围**

为了控制毕业设计工作量，建议划分为三个层次：

| 层次       | 建设内容                               | 优先级 |
| ---------- | -------------------------------------- | ------ |
| 基础业务层 | 用户、部门、角色、任务、日程、文件     | 必须   |
| 智能协同层 | 多 Agent、工具调用、任务规划、执行记录 | 核心   |
| 扩展应用层 | 工作流审批、统计分析、消息推送         | 进阶   |

建议不在第一版中实现过于复杂的企业级功能，例如跨组织租户、复杂财务审批、通用 RPA 和大规模分布式 Agent 集群。

这样更容易完成一个功能闭环、能够演示、能够答辩的毕业设计。

# **二、系统总体架构设计**

## **2.1 技术选型**

| 技术类别  | 技术                  | 具体用途             |
| --------- | --------------------- | -------------------- |
| 后端框架  | Spring Boot 3         | 后端业务开发         |
| AI 框架   | Spring AI             | 大模型接入、工具调用 |
| ORM       | MyBatis-Plus          | 数据库操作           |
| 数据库    | MySQL 8               | 业务数据存储         |
| 缓存      | Redis                 | 缓存、锁、任务状态   |
| 消息队列  | RabbitMQ              | 异步任务调度         |
| 工作流    | Flowable              | 审批流程管理         |
| 前端      | Vue 3                 | 前端开发             |
| 构建工具  | Vite                  | 前端工程构建         |
| UI 组件   | Element Plus          | 管理后台组件         |
| 状态管理  | Pinia                 | 前端状态管理         |
| HTTP 请求 | Axios                 | 前后端通信           |
| 实时通信  | SSE                   | Agent 执行过程推送   |
| 权限认证  | Spring Security + JWT | 登录与权限管理       |
| 图表      | ECharts               | 数据分析展示         |
| 部署      | Docker                | 应用容器化           |

模型选择方面，不绑定单一厂商，采用兼容 OpenAI API 的模型服务接口。

例如，可以接入 DeepSeek、通义千问以及其他提供兼容接口的模型服务。具体模型是否支持工具调用、多轮工具交互和结构化输出，需要在接入时进行验证。

## **2.2 系统架构图**

系统采用前后端分离架构，整体分为六层：

```
                 Vue3 + Element Plus
                         |
                    Axios / SSE
                         |
                 Spring Boot 3
                         |
       +-----------------+------------------+
       |                 |                  |
   用户权限模块       办公业务模块         AI Agent模块
       |                 |                  |
   Spring Security   Task Service      Agent Coordinator
   JWT               Schedule Service        |
   RBAC              File Service        +----+----+
                     Approval Service    |         |
                                      Planner    Executor
                                        Agent      Agents
                                                    |
                                           +--------+--------+
                                           |        |        |
                                        Task     Calendar  File
                                        Agent     Agent    Agent
                                           |        |        |
                                           +--------+--------+
                                                    |
                                              Tool Registry
                                                    |
                                      Spring Boot Business Services
                                                    |
             +------------------+------------------+----------------+
             |                  |                  |
           MySQL              Redis             RabbitMQ
             |                  |                  |
          业务数据           状态缓存           异步执行

                     Flowable 工作流引擎
                              |
                        SSE 实时推送
```

以上是逻辑架构。实际项目可以先采用单体 Spring Boot 应用，内部按业务模块划分，不需要一开始就拆成多个微服务。

## **2.3 核心业务执行架构**

系统中存在两类不同的执行机制：

**第一类：普通业务执行**

例如用户直接创建任务：

```
Vue 页面
   ↓
TaskController
   ↓
TaskService
   ↓
TaskMapper
   ↓
MySQL
```

**第二类：AI Agent 执行**

例如用户通过自然语言创建多个任务：

```
用户输入
   ↓
AgentController
   ↓
AgentCoordinator
   ↓
PlannerAgent
   ↓
任务规划结果
   ↓
RabbitMQ
   ↓
多个业务 Agent
   ↓
Function Calling
   ↓
业务 Service
   ↓
MySQL
   ↓
ReviewerAgent
   ↓
执行结果汇总
   ↓
SSE 推送前端
```

两条链路最终调用相同的业务 Service，避免 AI 模块重复实现业务逻辑。

# **三、多 Agent 协同架构设计**

这是本项目最重要的技术模块，也是毕业设计答辩时最值得重点展示的部分。

## **3.1 Agent 角色划分**

**Coordinator Agent（协调智能体）**

接收用户需求、分配 Agent、汇总执行结果

**Planner Agent（任务规划智能体）**

需求分析、步骤拆分、执行依赖关系生成

**Task Agent**

任务创建、分配、修改、查询

**Calendar Agent**

日程创建、会议安排、时间查询

**File Agent**

文件查询、分类、内容摘要

**Reviewer Agent**

结果检查、执行状态审核

Notification Agent 可以作为后续扩展的第六个业务智能体。

每个 Agent 有自己的系统提示词、职责边界、工具集合和执行规则。

| Agent       | 核心职责           | 可调用工具             |
| ----------- | ------------------ | ---------------------- |
| Coordinator | 协调执行、结果汇总 | Agent 调度工具         |
| Planner     | 分析需求、制定计划 | 用户查询、部门查询     |
| Task        | 任务业务操作       | 创建、修改、查询任务   |
| Calendar    | 日程业务操作       | 创建、查询、取消日程   |
| File        | 文件业务操作       | 文件搜索、文件摘要     |
| Reviewer    | 检查执行结果       | 执行记录查询、结果验证 |

注意：Planner 和 Coordinator 不应随意获得所有业务写入权限，业务操作权限只授予对应业务 Agent。

## **3.2 多 Agent 协同执行流程**

以用户提出以下需求为例：

> 帮我安排一次项目启动会议，给开发部创建一个项目准备任务，截止时间是本周五，并通知相关员工。

具体执行过程：

![PaiCLI Agent：项目介绍、源码教程、学习路线和面试指南 - 技术派 - Java技术社区 | RAG+Agent实战项目教程+AI助手](https://images.openai.com/static-rsc-4/yTtRNIIm4tt_0e_n4jKh_A83_zd0-X3e8zwMWYyT6SofThdb66g1LzIWBZt12Z6EoqtLTyrvTVVOsCPEyuoY569uoHiVOcwcsgbyVhGI-oqHB7NHL0ZhgPz1LaNj_RLGJw-XSYjNH6WpQF796KdqtumXT0WmI5P0TSZMpjL_YFkoofUJvhi6cVkymIIkcah2?purpose=fullsize)

**第一步：接收用户请求**

前端调用：

```
POST /api/agent/execute
```

参数：

```
{
  "sessionId": "10001",
  "message": "帮我安排一次项目启动会议，给开发部创建一个项目准备任务，截止时间是本周五，并通知相关员工"
}
```

**第二步：Coordinator 调用 Planner**

Planner 输出结构化执行计划：

```
{
  "goal": "完成项目启动准备",
  "steps": [
    {
      "stepId": "S1",
      "agent": "TASK",
      "action": "CREATE_TASK",
      "description": "创建项目准备任务",
      "dependsOn": []
    },
    {
      "stepId": "S2",
      "agent": "CALENDAR",
      "action": "CREATE_MEETING",
      "description": "创建项目启动会议",
      "dependsOn": []
    },
    {
      "stepId": "S3",
      "agent": "NOTIFICATION",
      "action": "SEND_NOTIFICATION",
      "description": "通知相关员工",
      "dependsOn": ["S1", "S2"]
    },
    {
      "stepId": "S4",
      "agent": "REVIEWER",
      "action": "VERIFY",
      "description": "检查执行结果",
      "dependsOn": ["S1", "S2", "S3"]
    }
  ]
}
```

这里的执行计划只是模型建议，后端必须进行 JSON Schema 校验、Agent 白名单校验、参数校验和依赖关系检查，不能直接执行模型返回的任意指令。

**第三步：任务分发**

Coordinator 将步骤分配给不同 Agent。

- Task Agent 创建项目准备任务。
- Calendar Agent 创建项目启动会议。
- 两者没有依赖关系，可以并行执行。

**第四步：通知 Agent 执行**

等待任务和会议创建成功后，Notification Agent 才执行通知操作。

**第五步：Reviewer 检查**

Reviewer 检查：

- 任务是否创建成功。
- 任务负责人是否正确。
- 截止日期是否正确。
- 会议是否成功创建。
- 通知是否发送成功。

**第六步：返回最终结果**

Coordinator 汇总各步骤结果，返回用户。

## **3.3 Agent 执行状态机**

建议为每个 Agent 执行步骤设计状态机。

## **Agent 执行状态流转**

PENDING 等待执行

RUNNING 正在执行

WAITING_CONFIRM 等待人工确认

SUCCESS 执行成功

FAILED 执行失败

RETRYING 正在重试

CANCELLED 已取消

SKIPPED 已跳过

主要流转逻辑

PENDING → RUNNING → SUCCESS

RUNNING → FAILED → RETRYING → RUNNING

RUNNING → WAITING_CONFIRM → RUNNING

PENDING / WAITING_CONFIRM → CANCELLED

建议设置以下执行规则：

- 最大重试次数：3 次。
- 工具调用超时时间：30 秒，可按工具类型调整。
- 单次任务最大执行步骤：10～20 步。
- 同一个步骤通过幂等键防止重复执行。
- 依赖步骤失败时，阻止下游步骤执行。
- 人工确认超时后，保持待确认状态，不擅自执行。

## **3.4 多 Agent 实现方式**

本项目不需要直接引入复杂的多 Agent 框架。

建议使用：

**Spring AI + 自定义 Agent 抽象类 + Coordinator 调度器 + RabbitMQ。**

设计统一接口：

```
public interface OfficeAgent {

    String getAgentType();

    AgentResult execute(AgentContext context);

}
```

定义上下文：

```
@Data
public class AgentContext {

    private Long executionId;

    private Long userId;

    private String sessionId;

    private String taskDescription;

    private Map<String, Object> variables;

}
```

定义执行结果：

```
@Data
public class AgentResult {

    private boolean success;

    private String message;

    private Object data;

    private String errorCode;

}
```

实现具体 Agent：

```
@Component
public class TaskAgent implements OfficeAgent {

    @Resource
    private ChatClient taskChatClient;

    @Resource
    private TaskService taskService;

    @Override
    public String getAgentType() {
        return "TASK";
    }

    @Override
    public AgentResult execute(AgentContext context) {

        // 1. 获取任务上下文
        // 2. 调用大模型理解任务
        // 3. 调用任务工具
        // 4. 执行业务逻辑
        // 5. 返回执行结果

        return new AgentResult();
    }
}
```

Coordinator 使用注册表管理 Agent：

```
@Component
public class AgentRegistry {

    private final Map<String, OfficeAgent> agents;

    public AgentRegistry(List<OfficeAgent> agentList) {
        this.agents = agentList.stream()
                .collect(Collectors.toMap(
                    OfficeAgent::getAgentType,
                    Function.identity()
                ));
    }

    public OfficeAgent getAgent(String type) {
        OfficeAgent agent = agents.get(type);

        if (agent == null) {
            throw new IllegalArgumentException(
                "Agent 不存在：" + type
            );
        }

        return agent;
    }
}
```

这样增加新的 Agent 时，不需要大幅修改 Coordinator。

## **3.5 Agent 工具调用设计**

工具层采用统一注册、分组授权的设计。

建议第一版实现以下工具：

| 工具             | 功能     |
| ---------------- | -------- |
| createTask       | 创建任务 |
| updateTask       | 修改任务 |
| queryTask        | 查询任务 |
| assignTask       | 分配任务 |
| createSchedule   | 创建日程 |
| querySchedule    | 查询日程 |
| searchEmployee   | 查询员工 |
| searchFile       | 搜索文件 |
| summarizeFile    | 文件摘要 |
| sendNotification | 发送通知 |

工具示例：

```
@Component
public class TaskTools {

    @Resource
    private TaskService taskService;

    @Tool(description = "根据任务名称、负责人和截止日期创建办公任务")
    public String createTask(
        @ToolParam(description = "任务名称")
        String title,

        @ToolParam(description = "任务负责人ID")
        Long assigneeId,

        @ToolParam(description = "截止日期，格式yyyy-MM-dd")
        String deadline
    ) {

        // 必须从可信上下文获取当前用户身份
        // 对 assigneeId 和部门权限进行校验

        return taskService.createByAgent(
            title,
            assigneeId,
            deadline
        );
    }
}
```

这里有一个重要的安全设计：

不能将当前登录用户 ID、角色、部门权限交给大模型自行决定。应通过后端认证上下文或 Spring AI 的 ToolContext 传递可信身份信息，并在 Service 层再次执行授权校验。

另外，发送通知、删除文件、取消会议等有副作用的操作，建议设置人工确认机制。

Spring AI 官方提供 `ChatClient`、工具调用以及工具执行生命周期管理能力，可以用它实现每个 Agent 的模型调用与工具循环。

Home+3



# **四、数据库设计**

数据库建议采用 MySQL 8，初期设计 20 张左右的核心业务表。

不建议把所有 Agent 信息都塞进一张表，也不建议让 Agent 的执行过程只保存在 Redis 中。

## **4.1 数据库总体分组**

| 分组       | 表名                                                         |
| ---------- | ------------------------------------------------------------ |
| 用户权限   | sys_user、sys_dept、sys_role、sys_user_role、sys_permission、sys_role_permission |
| 任务管理   | task_info、task_record、task_comment                         |
| 日程管理   | schedule_info、schedule_member                               |
| 文件管理   | file_info                                                    |
| 工作流     | approval_record                                              |
| Agent 核心 | agent_session、agent_message、agent_execution、agent_step、agent_tool_call |
| 消息通知   | notification                                                 |
| 系统配置   | sys_config、sys_operation_log                                |

其中，`agent_execution`、`agent_step`、`agent_tool_call` 是 AI 模块的核心数据表。

## **4.2 用户权限表**

**sys****_****user 用户表**

| 字段        | 类型         | 说明     |
| ----------- | ------------ | -------- |
| id          | BIGINT       | 主键     |
| username    | VARCHAR(50)  | 用户名   |
| password    | VARCHAR(255) | 加密密码 |
| real_name   | VARCHAR(50)  | 姓名     |
| phone       | VARCHAR(20)  | 手机号   |
| email       | VARCHAR(100) | 邮箱     |
| dept_id     | BIGINT       | 所属部门 |
| status      | TINYINT      | 状态     |
| create_time | DATETIME     | 创建时间 |

**sys****_****dept 部门表**

| 字段      | 类型         | 说明       |
| --------- | ------------ | ---------- |
| id        | BIGINT       | 主键       |
| dept_name | VARCHAR(100) | 部门名称   |
| parent_id | BIGINT       | 上级部门   |
| leader_id | BIGINT       | 部门负责人 |
| status    | TINYINT      | 部门状态   |

**sys****_****role 角色表**

| 字段        | 类型         | 说明     |
| ----------- | ------------ | -------- |
| id          | BIGINT       | 主键     |
| role_name   | VARCHAR(50)  | 角色名称 |
| role_code   | VARCHAR(50)  | 角色编码 |
| description | VARCHAR(255) | 描述     |

建议初始角色：

- SUPER_ADMIN：超级管理员。
- DEPT_MANAGER：部门管理人员。
- EMPLOYEE：普通员工。

## **4.3 任务管理表**

**task****_****info 任务信息表**

| 字段               | 类型         | 说明                |
| ------------------ | ------------ | ------------------- |
| id                 | BIGINT       | 主键                |
| task_no            | VARCHAR(50)  | 任务编号            |
| title              | VARCHAR(200) | 任务标题            |
| description        | TEXT         | 任务描述            |
| creator_id         | BIGINT       | 创建人              |
| assignee_id        | BIGINT       | 负责人              |
| dept_id            | BIGINT       | 所属部门            |
| priority           | TINYINT      | 优先级              |
| status             | TINYINT      | 任务状态            |
| progress           | INT          | 完成进度            |
| start_time         | DATETIME     | 开始时间            |
| deadline           | DATETIME     | 截止时间            |
| source_type        | TINYINT      | 创建来源            |
| agent_execution_id | BIGINT       | 关联 Agent 执行记录 |
| create_time        | DATETIME     | 创建时间            |

`source_type`：

- 0：人工创建。
- 1：AI 创建。

**task****_****record 任务操作记录表**

| 字段           | 类型        | 说明       |
| -------------- | ----------- | ---------- |
| id             | BIGINT      | 主键       |
| task_id        | BIGINT      | 任务 ID    |
| operator_id    | BIGINT      | 操作人     |
| operation_type | VARCHAR(50) | 操作类型   |
| old_value      | TEXT        | 原始值     |
| new_value      | TEXT        | 修改后的值 |
| operation_time | DATETIME    | 操作时间   |

## **4.4 日程管理表**

**schedule****_****info**

| 字段               | 类型         | 说明           |
| ------------------ | ------------ | -------------- |
| id                 | BIGINT       | 主键           |
| title              | VARCHAR(200) | 日程标题       |
| content            | TEXT         | 日程内容       |
| creator_id         | BIGINT       | 创建人         |
| start_time         | DATETIME     | 开始时间       |
| end_time           | DATETIME     | 结束时间       |
| location           | VARCHAR(255) | 地点           |
| schedule_type      | TINYINT      | 日程类型       |
| status             | TINYINT      | 状态           |
| agent_execution_id | BIGINT       | Agent 执行记录 |

**schedule****_****member**

| 字段              | 类型    | 说明     |
| ----------------- | ------- | -------- |
| id                | BIGINT  | 主键     |
| schedule_id       | BIGINT  | 日程 ID  |
| user_id           | BIGINT  | 参与人员 |
| attendance_status | TINYINT | 参与状态 |

## **4.5 Agent 核心数据表**

这是数据库设计中最值得重点展示的部分。

**agent****_****session：Agent 会话表**

| 字段          | 类型         | 说明     |
| ------------- | ------------ | -------- |
| id            | BIGINT       | 主键     |
| session_no    | VARCHAR(64)  | 会话编号 |
| user_id       | BIGINT       | 用户 ID  |
| session_title | VARCHAR(200) | 会话标题 |
| model_name    | VARCHAR(100) | 模型名称 |
| status        | TINYINT      | 会话状态 |
| create_time   | DATETIME     | 创建时间 |

**agent****_****message：对话记录表**

| 字段        | 类型        | 说明                      |
| ----------- | ----------- | ------------------------- |
| id          | BIGINT      | 主键                      |
| session_id  | BIGINT      | 会话 ID                   |
| role        | VARCHAR(30) | USER / ASSISTANT / SYSTEM |
| content     | LONGTEXT    | 消息内容                  |
| token_count | INT         | Token 数量                |
| create_time | DATETIME    | 创建时间                  |

**agent****_****execution：Agent 执行主表**

| 字段           | 类型        | 说明         |
| -------------- | ----------- | ------------ |
| id             | BIGINT      | 主键         |
| execution_no   | VARCHAR(64) | 执行编号     |
| session_id     | BIGINT      | 会话 ID      |
| user_id        | BIGINT      | 用户 ID      |
| user_request   | TEXT        | 用户原始需求 |
| execution_plan | JSON        | 执行计划     |
| status         | VARCHAR(30) | 执行状态     |
| total_steps    | INT         | 总步骤数     |
| success_steps  | INT         | 成功步骤数   |
| failed_steps   | INT         | 失败步骤数   |
| start_time     | DATETIME    | 开始时间     |
| end_time       | DATETIME    | 结束时间     |
| final_result   | LONGTEXT    | 最终结果     |

**agent****_****step：Agent 步骤执行表**

| 字段         | 类型        | 说明        |
| ------------ | ----------- | ----------- |
| id           | BIGINT      | 主键        |
| execution_id | BIGINT      | 执行主表 ID |
| step_no      | INT         | 步骤序号    |
| step_code    | VARCHAR(50) | 步骤编码    |
| agent_type   | VARCHAR(50) | Agent 类型  |
| action_type  | VARCHAR(50) | 操作类型    |
| description  | TEXT        | 执行描述    |
| depends_on   | JSON        | 依赖步骤    |
| input_data   | JSON        | 输入数据    |
| output_data  | JSON        | 输出数据    |
| status       | VARCHAR(30) | 执行状态    |
| retry_count  | INT         | 重试次数    |
| start_time   | DATETIME    | 开始时间    |
| end_time     | DATETIME    | 结束时间    |

**agent****_****tool****_****call：工具调用记录表**

| 字段           | 类型         | 说明       |
| -------------- | ------------ | ---------- |
| id             | BIGINT       | 主键       |
| execution_id   | BIGINT       | 执行编号   |
| step_id        | BIGINT       | 步骤 ID    |
| agent_type     | VARCHAR(50)  | 调用 Agent |
| tool_name      | VARCHAR(100) | 工具名称   |
| request_params | JSON         | 调用参数   |
| response_data  | JSON         | 返回数据   |
| status         | VARCHAR(30)  | 调用状态   |
| duration       | BIGINT       | 执行耗时   |
| error_message  | TEXT         | 错误信息   |
| create_time    | DATETIME     | 调用时间   |

建议再补充 `agent_approval` 或 `agent_confirmation` 表，用来记录人工确认操作的请求、确认人、确认时间和处理结果。

## **4.6 数据表关系设计**

核心关系：

```
sys_dept 1 -------- N sys_user

sys_user 1 -------- N task_info
sys_user 1 -------- N schedule_info

agent_session 1 --- N agent_message

agent_session 1 --- N agent_execution

agent_execution 1 - N agent_step

agent_step 1 ------ N agent_tool_call

agent_execution 1 - N task_info

schedule_info 1 --- N schedule_member
```

注意，数据库表之间可以通过逻辑外键关联。是否创建实际数据库外键，可以结合 MyBatis-Plus 的项目实践选择，但必须保证索引、唯一约束和业务关联完整。

# **五、后端代码结构设计**

建议采用 Maven 多模块结构。

## **5.1 项目目录**

```
office-ai-platform/
│
├── office-common/
│   ├── result/
│   ├── exception/
│   ├── enums/
│   ├── utils/
│   └── constants/
│
├── office-system/
│   ├── controller/
│   ├── service/
│   ├── mapper/
│   ├── entity/
│   ├── dto/
│   └── vo/
│
├── office-task/
│   ├── controller/
│   ├── service/
│   ├── mapper/
│   ├── entity/
│   └── dto/
│
├── office-schedule/
│
├── office-file/
│
├── office-workflow/
│
├── office-ai/
│   ├── controller/
│   │
│   ├── coordinator/
│   │   └── AgentCoordinator.java
│   │
│   ├── planner/
│   │   └── PlannerAgent.java
│   │
│   ├── agent/
│   │   ├── OfficeAgent.java
│   │   ├── TaskAgent.java
│   │   ├── CalendarAgent.java
│   │   ├── FileAgent.java
│   │   ├── NotificationAgent.java
│   │   └── ReviewerAgent.java
│   │
│   ├── tool/
│   │   ├── TaskTools.java
│   │   ├── CalendarTools.java
│   │   ├── FileTools.java
│   │   └── NotificationTools.java
│   │
│   ├── registry/
│   │   └── AgentRegistry.java
│   │
│   ├── executor/
│   │   ├── AgentExecutor.java
│   │   └── AgentStateMachine.java
│   │
│   ├── scheduler/
│   │   └── AgentTaskScheduler.java
│   │
│   ├── memory/
│   │   └── AgentMemoryService.java
│   │
│   ├── event/
│   │   └── AgentEventPublisher.java
│   │
│   └── config/
│       ├── AiModelConfig.java
│       └── AgentConfig.java
│
├── office-admin/
│
└── office-app/
    └── OfficeApplication.java
```

这里采用模块化单体架构，各模块职责独立，但共享统一的数据库和 Spring Boot 应用。

## **5.2 核心后端接口设计**

| 请求方式 | 接口                   | 说明            |
| -------- | ---------------------- | --------------- |
| POST     | /api/auth/login        | 登录            |
| GET      | /api/user/info         | 用户信息        |
| GET      | /api/task/page         | 任务分页        |
| POST     | /api/task/create       | 创建任务        |
| PUT      | /api/task/update       | 修改任务        |
| POST     | /api/task/assign       | 分配任务        |
| GET      | /api/schedule/calendar | 查询日历        |
| POST     | /api/schedule/create   | 创建日程        |
| POST     | /api/file/upload       | 上传文件        |
| GET      | /api/file/page         | 文件列表        |
| POST     | /api/agent/chat        | AI 对话         |
| POST     | /api/agent/execute     | 执行 Agent 任务 |
| GET      | /api/agent/stream/     | SSE 实时推送    |
| GET      | /api/agent/execution/  | 查询执行详情    |
| POST     | /api/agent/confirm/    | 人工确认        |
| POST     | /api/agent/cancel/     | 取消执行        |
| GET      | /api/admin/statistics  | 数据统计        |

## **5.3 异步任务架构**

用户提交 Agent 任务后，不建议让 HTTP 请求一直等待所有 Agent 执行结束。

建议采用：

```
用户提交任务
     ↓
AgentController
     ↓
创建执行记录
     ↓
RabbitMQ 发送消息
     ↓
立即返回 executionId
     ↓
Agent 消费者接收消息
     ↓
Coordinator 调度执行
     ↓
执行状态更新 Redis + MySQL
     ↓
SSE 推送前端
```

消息队列建议设计：

| 队列                | 用途       |
| ------------------- | ---------- |
| agent.plan.queue    | 任务规划   |
| agent.execute.queue | Agent 执行 |
| agent.retry.queue   | 失败重试   |
| agent.dead.queue    | 死信处理   |

注意：RabbitMQ 消息不能直接作为任务状态的唯一来源。任务状态以数据库为准，Redis 作为缓存；消费者要实现幂等消费和异常恢复。

## **5.4 Redis 设计**

| Redis Key        | 用途           | 过期时间   |
| ---------------- | -------------- | ---------- |
| login:token:     | 登录状态       | 按登录策略 |
| agent:execution: | 执行状态缓存   | 1 小时     |
| agent:lock:      | 执行互斥锁     | 短时租约   |
| agent:session:   | 会话上下文缓存 | 30 分钟    |
| task:detail:     | 任务详情缓存   | 30 分钟    |

Redis 分布式锁要设置合理的过期时间和安全释放机制，不要使用简单的 `SETNX` 后永不释放的方式。

# **六、前端 Vue3 页面设计**

前端建议采用一个统一的企业办公后台，左侧菜单导航，顶部用户信息和通知栏，主体区域展示业务页面。

## **6.1 系统整体页面布局**

建议左侧导航菜单：

```
智能办公平台
│
├── 工作台
│
├── 我的办公
│   ├── 我的任务
│   ├── 待办事项
│   ├── 日程管理
│   └── 文件管理
│
├── AI 智能助手
│   ├── AI 对话
│   ├── 智能任务创建
│   ├── Agent 执行中心
│   └── 执行历史
│
├── 工作流程
│   ├── 我的申请
│   ├── 待我审批
│   └── 审批记录
│
├── 团队协作
│   ├── 部门任务
│   ├── 团队日历
│   └── 团队工作量
│
└── 系统管理
    ├── 用户管理
    ├── 部门管理
    ├── 角色权限
    ├── 工作流配置
    ├── Agent 配置
    └── 数据统计
```

## **6.2 核心页面原型规划**

### **页面一：办公工作台**

![Flowboard - Dashboard Exploration by Galang Jati Saputra for Revo on Dribbble](https://images.openai.com/static-rsc-4/m6n-RQpI5jQVuppBqO_w1nJKIStuMzX4QHQRM_qYyIx-LMLZeqSfZIT7T5Gugq8ki4_aeXFaTC7FmQAYndpeJYUnVHx4Vz5AiiV_9GLnxMfTs8G_-JICvZtMNiYxn8DYeEeFJMQCPki7zkzG-zXyhF8y36GPRXpfLrf_UyZbpHL3E11vTJZt2TBAAyAS4Gzu?purpose=fullsize)

主要组件：

- 今日待办任务。
- 已完成任务数量。
- 逾期任务数量。
- 本周日程安排。
- 部门任务完成率。
- 最近任务动态。
- AI 助手快捷入口。

### **页面二：AI 智能助手**

![Agentic AI Startup Maisa Raises $25M from Lovable's… | StartupHub.ai](https://images.openai.com/static-rsc-4/a2YQMJjiFn_vn13JFssBNmf8GTviSvhpoI98Cw-j28zYqbxd8leI1t1GIsbc_buPwfXp6ptt2wKPkKxt2smJIi6DqVXATEpSyJ9zJJ-eYTbmRcidev-j_xl_-YrYYZKw5_TkyKiFnfsns2HNhrP8UJyaQ-rqZCKSFt6WN6EXpk-wTdGYns5xEb65UVHGr23M?purpose=fullsize)

这是整个项目最重要的演示页面。

建议采用左右布局：

左侧：

- 历史会话。
- 新建会话。
- 会话搜索。

右侧：

- AI 对话窗口。
- 用户输入框。
- Agent 执行过程。
- 工具调用详情。
- 执行结果展示。

执行过程中可以显示：

**AI 正在处理你的办公请求**

执行中

1. **Planner Agent**

   需求分析完成

2. **Task Agent**

   项目任务创建成功

3. **Calendar Agent**

   正在创建会议日程

4. **Reviewer Agent**

   等待前序步骤完成

示意界面：实际状态由后端 SSE 事件驱动，而非前端模拟。

### **页面三：Agent 执行中心**

![UX/UI Design for AI Agent Platform — Light Mode by Alyona Fadieieva for In Sync on Dribbble](https://images.openai.com/static-rsc-4/94SDjuC7kN1l0LB8JJKtqQam5owAE5JOIBCKL4gV9rbnIMc94C5qiS6epdW_ks1BUf7pEBcQd3cd7v4dQHLsdEUWSGgPjHGA1ThTt6iKWefETyuXUNyDnaZLuwU0H9jI0WVJ2WhuMLODfxQx0dZauCZkx61Lt31dVn6_H0QHwnWrzNMJi6XVwmY8YyRCm2F_?purpose=fullsize)

展示内容：

- 执行编号。
- 用户原始需求。
- 执行计划。
- Agent 分配情况。
- 每个步骤的执行状态。
- 工具调用参数。
- 工具执行结果。
- 执行耗时。
- 失败重试记录。

这个页面可以做成类似任务流程监控面板，非常适合毕业答辩展示。

### **页面四：任务管理**

![Taskly : My Tasks Page Design by Antora Yeasmin (Nataliya) on Dribbble](https://images.openai.com/static-rsc-4/-S8h1fFryq74v98wvd5eK3co5HETBBvRCkvrvTYkuu-8_oBkiYfuJX5aASWoOwf8Fp2sUB09oBtpV7DjiUDwAm6mt_oreGvNfY6GgVrUmf54TOhFwZlJF8w4lJQx7K2gMleUpngwVvMvvjxZF0lg-NhMqbr7zAr4U3fk6IQCw1uP0kDxilXIBULJP8MLDojQ?purpose=fullsize)

功能：

- 新增任务。
- 编辑任务。
- 删除任务。
- 分配任务。
- 修改任务状态。
- 任务进度更新。
- 任务评论。
- AI 创建任务。

### **页面五：日程管理**

![Calendar Dashboard by Ronas IT | UI/UX Team on Dribbble](https://images.openai.com/static-rsc-4/yKHRq3tStmoeIsvICKN-hEWxk0EfxpmjG7HZYqlsltFTAyfC0ySJCv51wSRaDkjvvMPwfPkLWjvpNkEp_GGTWHn1n2aCNvo39_vOCD1R7aiWUhTCANajHm-JwQl3Fp9d0q71WblXKdithNWV6OryZoqUjEtUSnlXS0ujaPHe3iFpBsmSETmSDlxdBPxldDA9?purpose=fullsize)

功能：

- 月视图。
- 周视图。
- 日视图。
- 新建会议。
- 参与人员管理。
- 会议提醒。
- AI 自动安排会议。

### **页面六：管理数据分析**

![TaskFlow — Team Performance Analytics Dashboard | SaaS Web App by ilias miah ✪ Hire Now for Confidency on Dribbble](https://images.openai.com/static-rsc-4/W-BDg5vP0QfQ1F8eYzjlgBwpum4ccn9G0es1NrHCReiBFoxumNzS-Q_6WK991hvr3SwlZ_SwSErnyAswqgOeUQFE3f3TzRiabHndqeuddFKphpxLEaGzPeBBWFpImqf7RfvhbcMYQrnpkoLXPUAoEi-uto3oqnvqM9jtlwUnpuheoT3A4WXAE8qMQBcr9Hv-?purpose=fullsize)

主要统计指标：

| 指标           | 说明               |
| -------------- | ------------------ |
| 用户数量       | 系统员工人数       |
| 任务总量       | 系统累计任务       |
| 任务完成率     | 已完成任务占比     |
| 任务逾期率     | 逾期任务占比       |
| Agent 执行次数 | AI 任务执行总数    |
| Agent 成功率   | 成功执行次数占比   |
| 工具调用次数   | 工具调用总次数     |
| 平均执行耗时   | Agent 执行平均时间 |

## **6.3 Vue 前端工程结构**

```
office-web/
│
├── src/
│   ├── api/
│   │   ├── auth.js
│   │   ├── task.js
│   │   ├── schedule.js
│   │   ├── file.js
│   │   ├── agent.js
│   │   └── admin.js
│   │
│   ├── assets/
│   ├── components/
│   │   ├── AppHeader.vue
│   │   ├── AppSidebar.vue
│   │   ├── AgentMessage.vue
│   │   ├── AgentExecution.vue
│   │   └── TaskCard.vue
│   │
│   ├── views/
│   │   ├── login/
│   │   ├── dashboard/
│   │   ├── task/
│   │   ├── schedule/
│   │   ├── file/
│   │   ├── agent/
│   │   ├── workflow/
│   │   ├── team/
│   │   └── system/
│   │
│   ├── router/
│   ├── stores/
│   ├── utils/
│   ├── hooks/
│   └── App.vue
│
├── package.json
└── vite.config.js
```

## **6.4 SSE 实时通信设计**

前端通过 SSE 接收 Agent 执行事件。

```
const eventSource = new EventSource(
  `/api/agent/stream/${executionId}`
);

eventSource.addEventListener("agent-step", (event) => {
  const data = JSON.parse(event.data);

  // 更新 Agent 步骤状态
  updateAgentStep(data);
});

eventSource.addEventListener("agent-tool", (event) => {
  const data = JSON.parse(event.data);

  // 显示工具调用记录
  appendToolLog(data);
});

eventSource.addEventListener("agent-finish", (event) => {
  const data = JSON.parse(event.data);

  // 显示最终执行结果
  showFinalResult(data);

  eventSource.close();
});
```

建议统一 SSE 事件格式：

```
{
  "eventId": "100001",
  "executionId": 10001,
  "eventType": "AGENT_STEP",
  "agentType": "TASK",
  "stepId": 1001,
  "status": "SUCCESS",
  "message": "项目任务创建成功"
}
```

正式开发时还需要考虑 SSE 断线重连、事件 ID、重复事件处理和执行结束后的连接关闭。

# **七、AI Agent 核心实现方案**

这一部分是项目的技术核心。

## **7.1 兼容 OpenAI API 的模型配置**

建议将模型配置放在 `application.yml`：

```
spring:
  ai:
    openai:
      api-key: ${AI_API_KEY}
      base-url: ${AI_BASE_URL}
      chat:
        options:
          model: ${AI_MODEL}
          temperature: 0.2
```

环境变量示例：

```
AI_API_KEY=your-api-key
AI_BASE_URL=your-model-api-base-url
AI_MODEL=your-model-name
```

不要将密钥提交到 GitHub，也不要将 API Key 暴露给 Vue 前端。

需要特别注意版本兼容：

- 项目使用 Spring Boot 3，应选择与 Spring Boot 3 兼容的 Spring AI 1.x 版本线，并锁定具体依赖版本。
- 不要直接照搬 Spring AI 2.x 文档中的全部配置和 API，因为目前的官方文档已经包含 2.x 版本内容。
- Flowable 也要选择与 Spring Boot 3 兼容的版本，不能仅凭 starter 名称判断兼容性。

Spring AI 官方的模型 API 提供模型供应商抽象和 ChatClient 能力，可以降低更换模型服务商时的改造成本。

Home+2



## **7.2 Planner Agent：任务规划实现**

Planner Agent 主要负责将自然语言转换为结构化任务计划。

例如：

用户输入：

> 帮我创建一个产品需求评审流程，先整理需求文档，然后安排评审会议，最后通知所有参与人。

Planner Agent 的系统提示词：

```
你是一个企业办公任务规划智能体。

你的职责是：
1. 理解用户的办公需求。
2. 将复杂需求拆解成多个执行步骤。
3. 为每个步骤选择合适的 Agent。
4. 分析步骤之间的依赖关系。
5. 输出符合 JSON Schema 的执行计划。

可用 Agent：
TASK
CALENDAR
FILE
NOTIFICATION
REVIEWER

规则：
1. 不允许创建不存在的 Agent。
2. 不允许编造用户、部门和文件信息。
3. 涉及真实数据修改时需要进行权限检查。
4. 涉及敏感操作时设置人工确认。
5. 不允许输出计划之外的任意代码。
```

规划结果使用 Java DTO 接收，而不是直接使用未经验证的字符串。

```
@Data
public class AgentPlan {

    private String goal;

    private List<AgentStepPlan> steps;

}

@Data
public class AgentStepPlan {

    private String stepId;

    private String agent;

    private String action;

    private String description;

    private List<String> dependsOn;

}
```

Planner 输出后，后端需要进行以下校验：

1. Agent 是否在白名单中。
2. action 是否属于允许操作。
3. 参数是否符合数据类型。
4. 依赖步骤是否存在。
5. 是否出现循环依赖。
6. 是否超过最大步骤数量。
7. 是否需要人工确认。

## **7.3 Coordinator Agent：协同调度实现**

Coordinator 不应该仅仅把多个 Agent 顺序调用一遍。

它应该具备：

- Agent 注册与发现。
- 任务步骤分发。
- 并行任务识别。
- 依赖关系检查。
- 执行状态管理。
- 异常捕获。
- 失败重试。
- 最终结果汇总。

推荐采用 DAG（有向无环图）任务编排方式。

例如：

```
                Planner
                   |
          +--------+--------+
          |                 |
       Task Agent       File Agent
          |                 |
          +--------+--------+
                   |
             Calendar Agent
                   |
          Notification Agent
                   |
             Reviewer Agent
                   |
                Result
```

真正实现时，Task Agent 和 File Agent 可以并行，后续 Calendar Agent 根据实际依赖关系启动。

Coordinator 的核心伪代码：

```
public void executePlan(Long executionId) {

    AgentPlan plan = planService.getPlan(executionId);

    while (hasPendingSteps(executionId)) {

        // 找到所有依赖已经满足的步骤
        List<AgentStep> readySteps =
                stepService.findReadySteps(executionId);

        if (readySteps.isEmpty()) {
            break;
        }

        // 将可执行步骤提交异步线程池
        for (AgentStep step : readySteps) {

            rabbitTemplate.convertAndSend(
                "agent.execute.queue",
                step
            );
        }

        // 等待异步执行结果由消费者回写
        // 下一轮重新计算可执行步骤
    }

    // 检查执行状态
    // 汇总执行结果
}
```

这段代码是调度逻辑示意。正式实现要使用数据库事务、消息确认、状态 CAS 更新和执行租约，不能在一个循环中无限等待消息。

## **7.4 Reviewer Agent：执行结果审核**

Reviewer Agent 负责验证实际业务结果，而不是仅仅判断其他 Agent 的回答是否合理。

例如：

```
Task Agent 返回：
项目准备任务创建成功。

Reviewer 检查：
1. 数据库中是否存在任务记录？
2. 任务负责人是否正确？
3. 截止日期是否正确？
4. 任务状态是否正常？

最终结果：
审核通过。
```

最好采用双重验证：

- 程序化验证：通过数据库和业务 Service 查询真实数据。
- AI 语义验证：判断结果是否符合用户原始需求。

AI 不应自行认定数据库操作成功。

## **7.5 Agent Memory 设计**

建议采用三级记忆机制：

| 类型     | 存储方式           | 内容                 |
| -------- | ------------------ | -------------------- |
| 短期记忆 | Redis              | 当前执行上下文       |
| 会话记忆 | MySQL              | 用户历史对话         |
| 长期知识 | MySQL 或向量数据库 | 办公知识、制度、文档 |

本科毕业设计第一版可以先实现前两种。

长期知识库作为进阶功能，可以增加：

- 文件内容提取。
- 文档分段。
- Embedding 向量化。
- 向量检索。
- RAG 知识问答。

例如用户问：

> 公司项目开发规范有哪些？

File Agent 可以检索相关制度文件，再结合 RAG 返回答案。

# **八、工作流引擎 Flowable 设计**

Flowable 不建议与 Agent 调度器混为一谈。

两者的职责不同：

| 系统              | 主要职责                         |
| ----------------- | -------------------------------- |
| Agent Coordinator | 决定如何拆分任务、调用哪个 Agent |
| Flowable          | 管理审批节点、流程流转、人工任务 |
| RabbitMQ          | 处理异步消息                     |
| Redis             | 缓存执行状态                     |
| MySQL             | 保存业务数据                     |

## **8.1 设计一个任务审批流程**

[Flowable BPMN：智能流程自动化技术全面指南 - 技术栈](https://images.openai.com/static-rsc-4/-tFRiGgcoPp3bbGZledpOfm3qafmJwcxBvzfiwFOfl3qzenCyT_i7uzHFYUNK8HXyxwUWniNy3KlKAg3WI2p9Ko8cXJJf3215SwbmAUzaWuSczXWDYLHJ0TzozU7RWdeF3eiWCMO5YaPZmPOpdE-STVhy7NWOzHbMEccxHg6OMs?purpose=inline)

[jishuzhan.net](https://jishuzhan.net/article/1951644652267941890?utm_source=chatgpt.com)

示例：

```
创建任务
   ↓
提交审批
   ↓
部门负责人审批
   ↓
   是否通过？
   /       \
  是        否
  ↓         ↓
任务生效   驳回申请
  ↓
员工执行
  ↓
任务完成
```

建议实现以下流程：

1. 任务审批。
2. 请假审批。
3. 文件发布审批。

## **8.2 AI 与 Flowable 的结合**

例如用户输入：

> 帮我提交一个项目预算审批申请。

AI 可以：

1. 理解审批意图。
2. 查询对应审批流程。
3. 提取申请内容。
4. 调用审批申请创建工具。
5. 启动 Flowable 流程实例。
6. 通知相关审批人。
7. 将审批实例编号返回用户。

但 AI 不能直接把审批状态改成通过，必须由实际审批人完成审批。

# **九、系统安全与异常处理设计**

这一部分虽然不如 Agent 演示直观，但对于毕业设计的完整性非常重要。

| 安全问题       | 解决方案                     |
| -------------- | ---------------------------- |
| 未授权访问     | Spring Security + JWT        |
| 越权查询任务   | 数据权限过滤                 |
| Agent 越权操作 | Tool 层 + Service 层双重校验 |
| 重复创建任务   | 幂等键                       |
| 消息重复消费   | 消费者幂等处理               |
| Agent 无限循环 | 最大调用轮数限制             |
| 模型输出异常   | JSON Schema 校验             |
| 模型调用超时   | 超时控制、有限重试           |
| 任务执行失败   | 状态记录、失败重试           |
| 敏感操作       | 人工确认机制                 |
| API Key 泄露   | 环境变量、密钥管理           |
| 日志泄露       | 敏感字段脱敏                 |

尤其需要强调：大模型输出属于不可信输入，不能直接拼接 SQL、执行 Shell 命令或绕过正常业务权限。

# **十、项目开发时间规划**

建议按照 8 周开发周期推进，先保证业务闭环，再完善 AI 能力。

## **8 周开发计划**

**第 1 周** **·** **项目初始化与基础框架**

12%

创建 Spring Boot、Vue 工程，配置 MySQL、Redis、JWT，完成登录和权限。

**第 2 周** **·** **基础办公业务**

25%

完成用户、部门、任务、日程、文件管理。

**第 3 周** **·** **AI 模型接入**

38%

接入兼容 OpenAI API 的模型，完成 AI 对话和 Function Calling。

**第 4 周** **·** **多 Agent 核心开发**

50%

实现 Coordinator、Planner、Task、Calendar、File、Reviewer Agent。

**第 5 周** **·** **任务编排与异步执行**

63%

实现 DAG、状态机、RabbitMQ、Redis、失败重试。

**第 6 周** **·** **工作流与前端完善**

76%

集成 Flowable、SSE，完善 Agent 执行中心。

**第 7 周** **·** **数据分析与系统测试**

88%

完成 ECharts、操作日志、异常处理和测试。

**第 8 周** **·** **部署与毕业设计材料**

100%

Docker 部署、系统演示、论文、答辩 PPT。

# **十一、项目测试与验收方案**

建议毕业设计不要只测试页面能否打开，还要验证 Agent 是否真正完成业务操作。

## **11.1 功能测试**

| 测试模块         | 测试内容             | 预期结果         |
| ---------------- | -------------------- | ---------------- |
| 用户登录         | 正确及错误密码       | 登录验证正常     |
| 任务管理         | 创建、修改、删除任务 | 数据正确保存     |
| 日程管理         | 创建会议、邀请员工   | 日程正常生成     |
| AI 对话          | 输入自然语言         | 正确识别用户意图 |
| Planner          | 复杂需求拆分         | 生成合法执行计划 |
| 多 Agent         | 多个 Agent 协同      | 按依赖关系执行   |
| Function Calling | 调用任务工具         | 完成真实业务操作 |
| RabbitMQ         | 异步执行             | 消息正常消费     |
| 失败重试         | 模拟工具异常         | 按策略重试       |
| SSE              | 观察执行过程         | 前端实时更新     |
| 权限控制         | 越权调用工具         | 拒绝非法操作     |
| Flowable         | 提交审批             | 正常流转         |

## **11.2 建议设计的实验指标**

为了让论文更有技术分析内容，可以设置以下测试指标：

- Agent 任务规划成功率。
- 多步骤任务执行成功率。
- 工具调用成功率。
- 平均任务执行时间。
- 失败重试恢复率。
- SSE 状态推送延迟。
- 不同复杂度任务的执行表现。

例如，设计 30 组办公场景测试，分别统计：

| 场景             | 预期验证内容         |
| ---------------- | -------------------- |
| 简单任务创建     | Task Agent           |
| 任务分配         | Planner + Task Agent |
| 创建会议         | Calendar Agent       |
| 文件查询与摘要   | File Agent           |
| 创建任务并通知   | 多 Agent 协同        |
| 多步骤审批       | Agent + Flowable     |
| 模拟工具调用失败 | 重试机制             |
| 未授权操作       | 权限控制             |

这里的 30 组是建议的实验样本量，不是预先设定的实验结果。最终论文应填写实际测试数据，不要预先编造成功率。

# **十三、最终项目交付清单**

建议最终形成以下交付成果：

**后端交付**

- Spring Boot 后端完整源码
- 多 Agent 核心代码
- Function Calling 工具实现
- RabbitMQ 异步调度
- Flowable 审批流程
- MySQL 数据库 SQL 文件
- API 接口文档

**前端交付**

- Vue3 完整源码
- 登录与权限页面
- 办公工作台
- 任务与日程管理
- AI 智能助手
- Agent 执行监控页面
- 管理员数据统计页面

# **十四、最终推荐：项目应该重点做出哪些特色？**

我建议不要平均分配开发时间。

对于这个项目，真正能够拉开与普通 OA 项目差距的，是以下四个特色。

[15 Real-World AI Agent Use Cases You Should Know (2026)](https://images.openai.com/static-rsc-4/tAjLX0Oo9oGHNAt9mqhKiO_iOEktDRsjevWfohzBK9srjbjvE8LKh9jM-6Etj2nOgt9dwxOE1mcdl61ZLWVbGlZBiew7Rq9v316VAUttLw9fg9v1TNzil64dpvVKTiy_RiALryhAwnimoxiL2Jb0Q7ZHdd2cx8ZuT4E7IdYQCJ8?purpose=inline)

**特色一：多 Agent 协同办公**

不同 Agent 负责不同业务，Coordinator 统一调度，Planner 负责拆分复杂需求。

核心创新点

[El Protocolo de Mensajería: Roles, Tools y Reasoning | Signal Dev](https://images.openai.com/static-rsc-4/GSWmvW90uA8-rQeBqd1SZbzt_lJUouHt3UWVGuNalUn9aR_f5Y-42b2ElilPyIhPtltmebgcOGGzAEFjGzGp5nVlh11xvrdeTFKOsTZ4pz9wLXJdaRV1qykF1FfC0Z5wPyTmzyIVa26kUvTeGVQLtJOZ8uEuS9bJI1RPpeZd1eE?purpose=inline)

**特色二：自然语言驱动真实业务**

用户通过自然语言创建任务、安排会议、搜索文件，不只是得到 AI 文本回复。

核心功能

[Building a Custom DAG Orchestration System for Experimentation](https://images.openai.com/static-rsc-4/i0zqhNPJQkkVuloH4zRiTqQeM-Ouw0sm9Hc2UDaVuddG6s1GERF2q4pR-GwNO7Ea37Xbsk4XhMkCQoEQcdhGVX6sSrB2Foh8oVhBfafeKbwkDAeY0BNNk_D8tHY93g7Kl-HFeUxUMLyK9rqEBiVlHOhnVEmjlvSvgfQJBZigeTU?purpose=inline)

**特色三：DAG 多步骤任务编排**

实现步骤依赖、并行执行、状态管理、失败重试和人工确认。

技术亮点

[NodaFlow – Visual AI Agent Builder for Business Automation](https://images.openai.com/static-rsc-4/iNqXPLXJqibBHYRGREvFB4U2NUpWT8z85gX-vuIen7AXf6418iwhfB3LXR7eb0Z1_vyWTiJZuRpIGg3fa6VemKq0g1BPqel7JBLR9PzxTpkP4zl14rkWlyGZihgNBzHy1ToffuDDenyDu6XX58h9oUgnE8xmOCrK6rUtP06mbLg?purpose=inline)

**特色四：Agent 可视化执行监控**

用户可以看到 Agent 分工、工具调用、执行进度和最终结果。

答辩展示亮点

## **十五、建议的实际开发优先级**

我再给你一个比较重要的建议：

**不要先开发所有 OA 页面，再最后接入 AI。**

应该优先完成一条真正可用的多 Agent 业务链路：

```
Vue3 输入自然语言
       ↓
Spring Boot 接收请求
       ↓
Coordinator Agent
       ↓
Planner Agent
       ↓
生成执行计划
       ↓
Task Agent + Calendar Agent
       ↓
Function Calling
       ↓
调用真实业务 Service
       ↓
MySQL 保存业务数据
       ↓
Reviewer Agent 检查结果
       ↓
SSE 实时展示执行过程
       ↓
返回最终结果
```

这条链路跑通之后，再逐步补充用户管理、文件管理、工作流审批和数据分析。

**最终技术组合建议：**

| 技术       | 最终选择                                |
| ---------- | --------------------------------------- |
| 后端       | Spring Boot 3                           |
| AI 框架    | Spring AI 1.x（兼容 Boot 3 的具体版本） |
| Agent 架构 | 自定义 Multi-Agent                      |
| 大模型     | 兼容 OpenAI API 的模型                  |
| 工具调用   | Spring AI Function Calling              |
| 任务编排   | 自定义 DAG + 状态机                     |
| 消息队列   | RabbitMQ                                |
| 缓存       | Redis                                   |
| 数据库     | MySQL 8                                 |
| 工作流     | Flowable                                |
| 前端       | Vue3 + Element Plus                     |
| 实时推送   | SSE                                     |
| 部署       | Docker                                  |

技术参考文档：

- [Spring AI 官方文档](https://docs.spring.io/spring-ai/reference/?utm_source=chatgpt.com)
- [Spring AI Tool Calling 官方文档](https://docs.spring.io/spring-ai/reference/api/tools.html?utm_source=chatgpt.com)
- [Spring AI ChatClient 官方文档](https://docs.spring.io/spring-ai/reference/api/chatclient.html?utm_source=chatgpt.com)
- [Flowable 官方文档](https://www.flowable.com/open-source/docs/?utm_source=chatgpt.com)