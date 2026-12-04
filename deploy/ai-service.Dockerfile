# Python LangChain AI 网关镜像（office-ai-service）
# 构建上下文为仓库根目录（deploy/docker-compose.yml 中 context: ..）
# 分层：先装依赖利用缓存，再拷贝源码

FROM python:3.12-slim

WORKDIR /app

# 依赖清单先拷贝，层缓存避免每次重新安装
COPY office-ai-service/requirements.txt ./requirements.txt
RUN pip install --no-cache-dir -r requirements.txt

# 拷贝服务源码
COPY office-ai-service/ ./

EXPOSE 8090

# 健康检查：slim 镜像无 curl，用 python 标准库；不依赖 API key（懒加载设计）
HEALTHCHECK --interval=15s --timeout=5s --retries=10 --start-period=10s \
    CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8090/health')"

CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8090"]
