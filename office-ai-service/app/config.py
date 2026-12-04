"""服务配置：统一读取环境变量，与 Java 侧 app.ai 配置同名注入。"""

import os


class Settings:
    """运行时配置（进程启动时读取一次）。"""

    def __init__(self) -> None:
        # 上游 OpenAI 兼容服务地址（原 Java AI_BASE_URL，改由本服务持有）
        self.base_url = os.getenv("AI_BASE_URL", "https://api.openai.com/v1")
        # 模型密钥：为空时 /v1/chat、/v1/agent 返回 503，服务本身仍可健康启动
        self.api_key = os.getenv("AI_API_KEY", "")
        # 模型名称
        self.model = os.getenv("AI_MODEL", "gpt-4o-mini")
        # 默认温度（请求可覆盖，与原 Java 默认值 0.2 保持一致）
        self.temperature = float(os.getenv("AI_TEMPERATURE", "0.2"))
        # 默认最大 token（请求可覆盖，与原 Java 默认值 2000 保持一致）
        self.max_tokens = int(os.getenv("AI_MAX_TOKENS", "2000"))
        # 内部共享令牌：Java 与本服务必须一致，用于 /v1/* 与工具回调双向鉴权
        self.internal_token = os.getenv(
            "AI_INTERNAL_TOKEN", "office-ai-dev-internal-token-change-me"
        )
        # Java 后端地址（工具回调目标）
        self.java_base_url = os.getenv("JAVA_BASE_URL", "http://localhost:8080").rstrip("/")
        # 上游模型读超时（毫秒）
        self.llm_timeout_ms = int(os.getenv("AI_LLM_TIMEOUT_MS", "60000"))
        # 上游模型重试次数：默认 0，重试统一由 Java 层负责，避免双重重试放大
        self.llm_max_retries = int(os.getenv("AI_LLM_MAX_RETRIES", "0"))
        # 工具回调超时（毫秒），须大于 Java 侧 tool-timeout-ms（30000）
        self.tool_timeout_ms = int(os.getenv("AI_TOOL_TIMEOUT_MS", "60000"))


# 进程级单例
settings = Settings()
