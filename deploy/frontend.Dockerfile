# 前端镜像（W8.1.1）
# 构建上下文为仓库根目录（deploy/docker-compose.yml 中 context: ..）
# 多阶段构建：Node 构建静态资源 → Nginx 托管并反向代理 /api

FROM node:20-alpine AS builder
WORKDIR /build

COPY office-web/package*.json ./
RUN npm ci --no-audit --no-fund || npm install --no-audit --no-fund

COPY office-web/ ./
RUN npm run build

FROM nginx:1.25-alpine AS runtime
COPY --from=builder /build/dist /usr/share/nginx/html
COPY deploy/nginx/nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80
