"""LLM 封装：ChatOpenAI 懒加载工厂、Java 消息转换、usage 提取、JSON 模式绑定。

重要：ChatOpenAI 在无 API key 时构造即抛 OpenAIError，
因此必须按请求懒加载，不能在模块导入时构造，否则离线容器无法启动。
"""

import json
from typing import Any, Dict, List, Optional, Tuple

from langchain_core.messages import (
    AIMessage,
    BaseMessage,
    HumanMessage,
    SystemMessage,
    ToolMessage,
)
from langchain_openai import ChatOpenAI

from .config import settings
from .schemas import ChatMessageModel, ToolCallModel


class MissingApiKeyError(Exception):
    """未配置 AI_API_KEY，端点转 503。"""


# 按 (model, temperature, max_tokens) 缓存实例，复用底层 httpx 连接池
_client_cache: Dict[Tuple[str, float, int], ChatOpenAI] = {}


def get_model(temperature: Optional[float] = None, max_tokens: Optional[int] = None,
              json_mode: bool = False) -> ChatOpenAI:
    """懒加载构造 ChatOpenAI（带缓存），未配置密钥时抛 MissingApiKeyError。"""
    if not settings.api_key:
        raise MissingApiKeyError("AI_API_KEY 未配置")
    temp = settings.temperature if temperature is None else temperature
    tokens = settings.max_tokens if max_tokens is None else max_tokens
    key = (settings.model, temp, tokens)
    client = _client_cache.get(key)
    if client is None:
        client = ChatOpenAI(
            model=settings.model,
            api_key=settings.api_key,
            base_url=settings.base_url,
            temperature=temp,
            max_tokens=tokens,
            timeout=settings.llm_timeout_ms / 1000.0,
            max_retries=settings.llm_max_retries,
        )
        _client_cache[key] = client
    if json_mode:
        # langchain-openai 1.8.6 无 response_format 构造字段，需 bind 传入
        return client.bind(response_format={"type": "json_object"})
    return client


def to_langchain_messages(messages: List[ChatMessageModel]) -> List[BaseMessage]:
    """Java LlmMessage 列表 → LangChain 消息列表。"""
    result: List[BaseMessage] = []
    for message in messages:
        role = (message.role or "").lower()
        content = message.content or ""
        if role == "system":
            result.append(SystemMessage(content=content))
        elif role == "user":
            result.append(HumanMessage(content=content))
        elif role == "tool":
            result.append(ToolMessage(
                content=content,
                tool_call_id=message.toolCallId or "",
                name=message.toolName or "",
            ))
        else:
            # assistant：可能携带 tool_calls（arguments 为 JSON 字符串需还原为 dict）
            tool_calls = []
            for call in message.toolCalls or []:
                try:
                    args = json.loads(call.arguments or "{}")
                except (TypeError, ValueError):
                    args = {}
                tool_calls.append({
                    "id": call.id or "",
                    "type": "function",
                    "name": call.name or "",
                    "args": args,
                })
            result.append(AIMessage(content=content, tool_calls=tool_calls or None))
    return result


def tool_calls_out(message: AIMessage) -> List[ToolCallModel]:
    """AIMessage 的 tool_calls → 契约结构（arguments 还原为 JSON 字符串）。"""
    out: List[ToolCallModel] = []
    for call in message.tool_calls or []:
        out.append(ToolCallModel(
            id=call.get("id"),
            name=call.get("name"),
            arguments=json.dumps(call.get("args") or {}, ensure_ascii=False),
        ))
    return out


def usage_of(message: BaseMessage) -> Tuple[int, int]:
    """单条消息 usage → (prompt_tokens, completion_tokens)，两级兜底。"""
    meta = getattr(message, "usage_metadata", None)
    if meta:
        return int(meta.get("input_tokens") or 0), int(meta.get("output_tokens") or 0)
    token_usage = (getattr(message, "response_metadata", None) or {}).get("token_usage") or {}
    return int(token_usage.get("prompt_tokens") or 0), int(token_usage.get("completion_tokens") or 0)


def is_synthetic(message: BaseMessage) -> bool:
    """是否为 ModelCallLimitMiddleware 追加的合成消息（轮数超限标记）。"""
    if not isinstance(message, AIMessage):
        return False
    content = message.content if isinstance(message.content, str) else ""
    return content.startswith("Model call limits exceeded")
