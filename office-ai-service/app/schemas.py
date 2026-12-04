"""请求/响应契约模型：字段名与 Java DTO（LlmChatRequest/LlmChatResponse 等）严格一致。"""

from typing import Any, Dict, List, Optional

from pydantic import BaseModel, Field


class ToolCallModel(BaseModel):
    """模型发起的工具调用（对应 Java LlmToolCall）。"""

    id: Optional[str] = None
    name: Optional[str] = None
    # 参数 JSON 字符串（由模型生成）
    arguments: Optional[str] = None


class ChatMessageModel(BaseModel):
    """对话消息（对应 Java LlmMessage，role 为 system/user/assistant/tool）。"""

    role: str
    content: Optional[str] = None
    toolCalls: Optional[List[ToolCallModel]] = Field(default=None, alias="toolCalls")
    toolCallId: Optional[str] = Field(default=None, alias="toolCallId")
    toolName: Optional[str] = Field(default=None, alias="toolName")

    model_config = {"populate_by_name": True}


class ToolDefinitionModel(BaseModel):
    """提供给模型的工具定义（对应 Java LlmToolDefinition）。"""

    name: str
    description: str
    parameters: Dict[str, Any] = Field(default_factory=dict)


class ChatRequestModel(BaseModel):
    """单次补全请求（对应 Java LlmChatRequest）。"""

    messages: List[ChatMessageModel] = Field(default_factory=list)
    tools: List[ToolDefinitionModel] = Field(default_factory=list)
    jsonMode: bool = False
    temperature: Optional[float] = None
    maxTokens: Optional[int] = None


class ChatResponseModel(BaseModel):
    """单次补全响应（对应 Java LlmChatResponse，totalTokens 为计算属性不输出）。"""

    content: Optional[str] = None
    toolCalls: List[ToolCallModel] = Field(default_factory=list)
    promptTokens: int = 0
    completionTokens: int = 0


class ToolContextModel(BaseModel):
    """工具执行上下文（对应 Java ToolContext，由 Java 可信身份构造后原样回传）。"""

    userId: Optional[int] = None
    username: Optional[str] = None
    deptId: Optional[int] = None
    roles: List[str] = Field(default_factory=list)
    permissions: List[str] = Field(default_factory=list)
    executionId: Optional[int] = None
    stepId: Optional[int] = None
    stepCode: Optional[str] = None
    agentType: Optional[str] = None
    sessionId: Optional[int] = None
    variables: Dict[str, Any] = Field(default_factory=dict)


class AgentRequestModel(BaseModel):
    """Agent 工具循环请求（Java LangChainAgentClient → 本服务）。"""

    messages: List[ChatMessageModel] = Field(default_factory=list)
    tools: List[ToolDefinitionModel] = Field(default_factory=list)
    toolContext: ToolContextModel
    maxRounds: int = 5


class AgentResponseModel(BaseModel):
    """Agent 工具循环响应。"""

    content: str = ""
    promptTokens: int = 0
    completionTokens: int = 0
    roundsExceeded: bool = False


class ToolExecuteRequestModel(BaseModel):
    """内部工具回调请求（本服务 → Java InternalToolController）。"""

    agentType: str
    toolName: str
    args: Dict[str, Any] = Field(default_factory=dict)
    context: Dict[str, Any] = Field(default_factory=dict)
