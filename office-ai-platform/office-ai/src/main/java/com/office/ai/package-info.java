/**
 * AI 模块：多智能体协同办公核心。
 *
 * <p>按《02-架构设计》第 7 节组织子包：</p>
 * <ul>
 *   <li>{@code coordinator} — AgentCoordinator，DAG 编排与结果汇总</li>
 *   <li>{@code planner} — PlannerAgent，需求拆分与执行计划生成</li>
 *   <li>{@code agent} — OfficeAgent 接口与 Task/Calendar/File/Notification/Reviewer Agent</li>
 *   <li>{@code tool} — Function Calling 工具层（分组授权）</li>
 *   <li>{@code registry} — AgentRegistry 注册表</li>
 *   <li>{@code executor} — AgentExecutor 与状态机</li>
 *   <li>{@code scheduler} — 异步任务调度（RabbitMQ）</li>
 *   <li>{@code memory} — 会话与执行上下文记忆</li>
 *   <li>{@code event} — SSE 事件发布</li>
 *   <li>{@code config} — 模型与 Agent 配置</li>
 * </ul>
 *
 * <p>实现任务见《05-开发计划》W3～W5。</p>
 */
package com.office.ai;
