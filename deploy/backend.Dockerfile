# 后端镜像（W8.1.1）
# 构建上下文为仓库根目录（deploy/docker-compose.yml 中 context: ..）
# 多阶段构建：Maven 编译 → JRE 运行

FROM maven:3.9-eclipse-temurin-17 AS builder
WORKDIR /build/office-ai-platform

# 先拷贝各模块 pom，利用 Docker 层缓存避免每次重新下载依赖
COPY office-ai-platform/pom.xml ./pom.xml
COPY office-ai-platform/office-common/pom.xml office-common/pom.xml
COPY office-ai-platform/office-system/pom.xml office-system/pom.xml
COPY office-ai-platform/office-task/pom.xml office-task/pom.xml
COPY office-ai-platform/office-schedule/pom.xml office-schedule/pom.xml
COPY office-ai-platform/office-file/pom.xml office-file/pom.xml
COPY office-ai-platform/office-workflow/pom.xml office-workflow/pom.xml
COPY office-ai-platform/office-ai/pom.xml office-ai/pom.xml
COPY office-ai-platform/office-admin/pom.xml office-admin/pom.xml
COPY office-ai-platform/office-app/pom.xml office-app/pom.xml
RUN mvn -q -B -DskipTests dependency:go-offline || true

# 拷贝全部后端源码并打包（跳过测试，测试在 CI/本地执行）
COPY office-ai-platform/ ./
RUN mvn -q -B -DskipTests clean package

FROM eclipse-temurin:17-jre AS runtime
WORKDIR /app

# 时区与上传目录；上传目录由 compose 挂载持久化
ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms256m -Xmx512m" \
    FILE_UPLOAD_DIR=/app/uploads
# curl 用于容器健康检查（/actuator/health）
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl tzdata \
    && rm -rf /var/lib/apt/lists/* \
    && mkdir -p /app/uploads

COPY --from=builder /build/office-ai-platform/office-app/target/office-app-1.0.0.jar app.jar

EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
