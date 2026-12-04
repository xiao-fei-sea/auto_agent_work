"""Python LangChain AI 网关服务入口。

端点：
- GET  /health   健康检查（不依赖 API key，离线模式也可用）
- POST /v1/chat  单次补全（LangChain ChatOpenAI，供 Java LlmClient 代理调用）
- POST /v1/agent Agent 工具循环（LangChain create_agent，工具回调 Java 执行）

安全边界：/v1/* 均校验 X-Internal-Token（与 Java AI_INTERNAL_TOKEN 一致），
防止外部直接伪造 toolContext 提权调用工具。
"""

import logging
from typing import Callable, Optional

from fastapi import FastAPI, Header, HTTPException, Request
from fastapi.responses import JSONResponse

from .agent import run_agent
from .config import settings
from .llm import MissingApiKeyError, get_model, to_langchain_messages, tool_calls_out, usage_of
from .schemas import (
    AgentRequestModel,
    AgentResponseModel,
    ChatRequestModel,
    ChatResponseModel,
)

logging.basicConfig(level=logging.INFO)
log = logging.getLogger(__name__)

app = FastAPI(
    title="Office AI Service",
    description="Python LangChain AI 网关（单次补全 + Agent 工具循环）",
    version="1.0.0",
    docs_url=None,
    redoc_url=None,
    openapi_url=None,
)


def _require_token(x_internal_token: Optional[str]) -> None:
    """内部令牌校验：缺失或不匹配一律 401（fail-closed）。"""
    if not settings.internal_token or x_internal_token != settings.internal_token:
        raise HTTPException(status_code=401, detail="内部令牌无效")


@app.get("/health")
def health():
    """健康检查：不触碰模型，离线（无 key）时同样返回 ok。"""
    return {"status": "ok", "model": settings.model, "configured": bool(settings.api_key)}


@app.post("/v1/chat", response_model=ChatResponseModel)
def chat(request: ChatRequestModel,
         x_internal_token: Optional[str] = Header(default=None)):
    """单次补全：消息 + 可选工具定义 + JSON 模式。"""
    _require_token(x_internal_token)
    try:
        model = get_model(
            temperature=request.temperature,
            max_tokens=request.maxTokens,
            json_mode=request.jsonMode,
        )
    except MissingApiKeyError as exc:
        raise HTTPException(status_code=503, detail=str(exc))

    messages = to_langchain_messages(request.messages)
    kwargs = {}
    if request.tools:
        # 契约保留 tools 字段（重构后 Java 侧实际只传空列表）
        kwargs["tools"] = [
            {"type": "function", "function": {
                "name": t.name,
                "description": t.description,
                "parameters": t.parameters,
            }}
            for t in request.tools
        ]
    try:
        response = model.invoke(messages, **kwargs)
    except Exception as exc:
        log.warning("上游模型调用失败：%s", exc)
        # 透传为 503，Java 层按网络错误重试/降级
        raise HTTPException(status_code=503, detail=f"上游模型调用失败：{exc}")

    prompt, completion = usage_of(response)
    return ChatResponseModel(
        content=response.content if isinstance(response.content, str) else None,
        toolCalls=tool_calls_out(response),
        promptTokens=prompt,
        completionTokens=completion,
    )


@app.post("/v1/agent", response_model=AgentResponseModel)
def agent(request: AgentRequestModel,
          x_internal_token: Optional[str] = Header(default=None)):
    """Agent 工具循环：模型决定调用工具时由本服务回调 Java 执行。"""
    _require_token(x_internal_token)
    try:
        get_model()  # 提前校验密钥，未配置直接 503
    except MissingApiKeyError as exc:
        raise HTTPException(status_code=503, detail=str(exc))

    try:
        return run_agent(request)
    except MissingApiKeyError as exc:
        raise HTTPException(status_code=503, detail=str(exc))
    except Exception as exc:
        log.warning("Agent 循环失败：%s", exc)
        raise HTTPException(status_code=503, detail=f"Agent 循环失败：{exc}")


@app.exception_handler(HTTPException)
def _http_exception_handler(request: Request, exc: HTTPException):
    """统一错误响应为 JSON（FastAPI 默认已是 JSON，此处保证 detail 字段存在）。"""
    return JSONResponse(status_code=exc.status_code, content={"detail": exc.detail})
