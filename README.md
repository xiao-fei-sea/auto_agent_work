# 基于 SpringBoot + Vue + 多 Agent 协同的智能办公平台

一个具备实际业务执行能力的 AI 智能办公协同平台：既提供完整的 OA 业务能力（用户权限、任务、日程、文件、审批），也支持通过自然语言驱动多 Agent 协同，完成"理解意图 → 拆解任务 → 调用业务工具 → 回写业务数据"的自动化执行。

架构上采用 **Java + Python 双服务**：Java 承载业务逻辑与权限体系，Python（FastAPI + LangChain）承载 LLM 调用与 Agent 工具循环，两者通过内部 REST 契约对接；AI 服务不可用时自动降级为规则引擎，核心功能不受影响。

## 技术栈

| 层 | 技术 |
|---|---|
| 后端（Java） | Java 17、Spring Boot 3.3、Spring Security + JWT、MyBatis-Plus、AOP、RabbitMQ、Redis、SSE |
| AI 服务（Python） | Python 3.12、FastAPI、LangChain、LangChain-OpenAI、Pydantic、httpx |
| 前端 | Vue 3、Vite、Pinia、Element Plus、ECharts、Axios |
| 中间件 / 部署 | MySQL 8.0、Redis 7、RabbitMQ 3.12、Nginx、Docker Compose |

## 仓库结构

```
├── office-ai-platform/   # Java 后端（Maven 多模块）
│   ├── office-common/    #   通用：统一返回、异常、JWT、数据权限、脱敏工具
│   ├── office-system/    #   系统管理：用户 / 角色 / 部门 / 权限（RBAC）
│   ├── office-task/      #   任务管理
│   ├── office-schedule/  #   日程与考勤
│   ├── office-file/      #   文件管理
│   ├── office-workflow/  #   审批工作流
│   ├── office-ai/        #   AI 编排：Agent、规划器（DAG）、工具注册与权限、SSE、MQ 消费
│   ├── office-admin/     #   管理端：操作日志（AOP）、统计看板、系统配置
│   └── office-app/       #   启动模块（聚合配置）
├── office-ai-service/    # Python AI 网关（FastAPI + LangChain）
│   └── app/              #   /v1/chat、/v1/agent 端点；工具循环；回调 Java 执行工具
├── office-web/           # Vue 3 前端
├── deploy/               # Docker Compose、Dockerfile、Nginx、初始化 SQL、环境变量模板
└── docs/                 # 设计文档
```

## 核心设计

**Java ↔ Python 对接**
- REST + JSON 契约：Java DTO 与 pydantic 模型字段严格对齐
- 回调式工具执行：Python 侧工具经内部接口回调 Java 执行，**权限校验始终留在 Java 侧**，AI 无法绕过权限体系
- 内部共享令牌鉴权（常量时间比较，防时序攻击）
- 差异化重试：无副作用的 chat 请求可重试；会真实执行工具的 agent 请求绝不重试

**Agent 工具循环（Python）**
- LangChain `create_agent` 多轮 Function Calling
- 轮数双保险：`ModelCallLimitMiddleware` 正常限流 + `recursion_limit` 捕获兜底
- 工具异常一律转错误串回传模型，单工具失败不中断整体循环
- JSON Schema 经 Pydantic 动态生成工具参数模型

**任务编排（Java）**
- LLM 任务规划 + DAG 静态校验（环检测、依赖存在性），不合格降级规则引擎
- RabbitMQ 异步执行削峰、Redis 锁防重复触发、SSE 实时推送进度
- 关键操作人工确认（Human-in-the-loop）后才真正执行

**可用性**
- `AI_ENABLED=false` / 密钥缺失 / 模型异常 → 自动切换离线规则引擎，核心办公功能可用
- 全链路 Docker Compose 编排，各服务带健康检查探活

## 快速开始

### Docker 一键部署

```powershell
cd deploy
Copy-Item .env.example .env   # 按需修改密码、密钥、端口
docker compose up -d --build
```

访问 `http://localhost`（前端），后端 `http://localhost:8080`，AI 网关 `http://localhost:8090/health`。

> 默认 `AI_ENABLED=false`，不配置模型密钥也能完整演示（离线规则引擎）。启用 AI：在 `.env` 中填 `AI_API_KEY` 并设 `AI_ENABLED=true` 后 `docker compose up -d`。

### 本地开发

1. **中间件**：MySQL（导入 `deploy/sql/init.sql`）、Redis、RabbitMQ，连接信息见 `office-ai-platform/office-app/src/main/resources/application-dev.yml`
2. **后端**：`cd office-ai-platform; mvn spring-boot:run`（office-app 模块，默认端口 8080）
3. **Python AI 网关**（可选）：
   ```powershell
   cd office-ai-service
   pip install -r requirements.txt
   uvicorn app.main:app --port 8090
   ```
4. **前端**：
   ```powershell
   cd office-web
   npm install
   npm run dev
   ```

## 测试

```powershell
cd office-ai-platform
mvn test        # 34 个单测：规划器、DAG 校验、LLM 客户端桩测、内部回调鉴权等
```
