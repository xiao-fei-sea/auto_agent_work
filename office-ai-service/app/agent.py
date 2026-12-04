"""Agent 工具循环：用 LangChain create_agent 替代原 Java 手写 Function Calling 循环。

轮数上限由 ModelCallLimitMiddleware 控制（对应原 MAX_MODEL_ROUNDS），
兜底用 recursion_limit 捕获 GraphRecursionError。
"""

import logging
from typing import List, Tuple

from langchain.agents import create_agent
from langchain.agents.middleware import ModelCallLimitMiddleware
from langgraph.errors import GraphRecursionError

from .llm import get_model, is_synthetic, to_langchain_messages, usage_of
from .schemas import AgentRequestModel, AgentResponseModel, ToolDefinitionModel, ToolContextModel
from .tools import build_tools

log = logging.getLogger(__name__)

# 轮数超限时返回给用户的固定文案（与原 Java 实现一致）
ROUNDS_EXCEEDED_TEXT = "本次请求涉及的操作较多，已超出单轮对话处理上限，请拆分后再试。"


def run_agent(request: AgentRequestModel) -> AgentResponseModel:
    """执行一次带工具的 Agent 循环，返回最终回复与 token 统计。"""
    model = get_model()
    tools = build_tools(request.tools, request.toolContext)
    agent = create_agent(
        model=model,
        tools=tools,
        system_prompt=None,  # system 作为首条消息随 messages 透传（与 Java 现有构造一致）
        middleware=[
            ModelCallLimitMiddleware(run_limit=max(1, request.maxRounds), exit_behavior="end"),
        ],
    )

    messages = to_langchain_messages(request.messages)
    prompt_tokens = 0
    completion_tokens = 0
    rounds_exceeded = False
    try:
        state = agent.invoke(
            {"messages": messages},
            config={"recursion_limit": 2 * max(1, request.maxRounds) + 10},
        )
    except GraphRecursionError:
        # 兜底：库层步数超限（正常情况下 ModelCallLimitMiddleware 先生效）
        log.warning("Agent 循环触发 recursion_limit")
        state = {"messages": messages}
        rounds_exceeded = True

    final_messages = state.get("messages") or []
    # 累加全部模型调用的 usage
    for message in final_messages:
        prompt, completion = usage_of(message)
        prompt_tokens += prompt
        completion_tokens += completion

    # 从后往前找最后一条非合成 AIMessage
    content = ""
    for message in reversed(final_messages):
        if is_synthetic(message):
            rounds_exceeded = True
            continue
        if hasattr(message, "tool_calls"):
            content = message.content if isinstance(message.content, str) else ""
            if message.tool_calls:
                # 模型还想继续调用工具但被拦截 → 轮数超限
                rounds_exceeded = True
            break

    if rounds_exceeded:
        content = ROUNDS_EXCEEDED_TEXT

    return AgentResponseModel(
        content=content,
        promptTokens=prompt_tokens,
        completionTokens=completion_tokens,
        roundsExceeded=rounds_exceeded,
    )
