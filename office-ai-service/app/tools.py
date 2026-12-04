"""工具构造：把 Java 下发的 JSON Schema 工具定义转为 LangChain StructuredTool。

工具执行不在本服务：函数体通过 HTTP 回调 Java 内部端点，
由 Java ToolRegistry 完成分组授权、权限点校验与调用留痕（身份来自可信 Token，不来自模型）。
"""

import json
from typing import Any, Dict, List

import httpx
from langchain_core.tools import StructuredTool
from pydantic import Field, create_model

from .config import settings
from .schemas import ToolContextModel, ToolDefinitionModel, ToolExecuteRequestModel

# JSON Schema 类型 → Python 类型
_TYPE_MAP = {
    "string": str,
    "integer": int,
    "number": float,
    "boolean": bool,
    "array": list,
    "object": dict,
}


def build_args_schema(name: str, parameters: Dict[str, Any]):
    """从 JSON Schema（{type,properties,required}）动态生成 pydantic 模型。"""
    properties = (parameters or {}).get("properties") or {}
    required = set((parameters or {}).get("required") or [])
    fields: Dict[str, Any] = {}
    for prop_name, prop_schema in properties.items():
        prop_type = _TYPE_MAP.get((prop_schema or {}).get("type", "string"), str)
        description = (prop_schema or {}).get("description")
        if prop_name in required:
            # 必填：不给默认值
            fields[prop_name] = (prop_type, ...)
        else:
            # 可选：默认 None，允许模型省略
            fields[prop_name] = (prop_type | None, None)
        if description:
            # 描述通过 Field 附加
            default = fields[prop_name][1]
            if default is ...:
                fields[prop_name] = (prop_type, Field(..., description=description))
            else:
                fields[prop_name] = (prop_type | None, Field(default, description=description))
    return create_model(f"{name}_args", **fields)


def _execute_on_java(agent_type: str, tool_name: str, args: Dict[str, Any],
                     context: Dict[str, Any]) -> str:
    """回调 Java 内部端点执行工具；任何异常都转错误串返回，绝不抛出（保持对话不中断）。"""
    payload = ToolExecuteRequestModel(
        agentType=agent_type,
        toolName=tool_name,
        args=args or {},
        context=context or {},
    )
    url = f"{settings.java_base_url}/api/internal/agent/tools/execute"
    try:
        with httpx.Client(timeout=settings.tool_timeout_ms / 1000.0) as client:
            response = client.post(
                url,
                json=payload.model_dump(),
                headers={"X-Internal-Token": settings.internal_token},
            )
        body = response.json()
        if body.get("code") == 200:
            # 成功：data 作为工具结果回传模型（与原 executeTool 行为一致）
            return json.dumps(body.get("data"), ensure_ascii=False)
        # 业务失败（权限/缺参等）：转错误串，与原 executeTool 的 catch 分支一致
        return json.dumps(
            {"success": False, "error": body.get("message") or "工具执行失败"},
            ensure_ascii=False,
        )
    except Exception as exc:  # 网络/超时/非 JSON 响应
        return json.dumps(
            {"success": False, "error": f"工具服务不可用：{exc}"},
            ensure_ascii=False,
        )


def build_tools(definitions: List[ToolDefinitionModel],
                tool_context: ToolContextModel) -> List[StructuredTool]:
    """工具定义列表 → LangChain StructuredTool 列表（回调 Java 执行）。"""
    context_dict = tool_context.model_dump()
    agent_type = tool_context.agentType or "CHAT"
    tools: List[StructuredTool] = []
    for definition in definitions:
        args_schema = build_args_schema(definition.name, definition.parameters)

        def _make(name: str, agent: str):
            def _invoke(**kwargs: Any) -> str:
                return _execute_on_java(agent, name, kwargs, context_dict)
            return _invoke

        tools.append(StructuredTool.from_function(
            func=_make(definition.name, agent_type),
            name=definition.name,
            description=definition.description,
            args_schema=args_schema,
        ))
    return tools
