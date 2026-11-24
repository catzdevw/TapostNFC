# Multi-stage, deterministic Node 22 build. No runtime Node or Vite proxy.
FROM node:22-alpine AS build
WORKDIR /web
COPY frontend/package*.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM nginx:1.27-alpine
COPY --from=build /web/dist/ /usr/share/nginx/html/
COPY ops/deploy/nginx.conf.template /etc/nginx/templates/default.conf.template
# nginx official entrypoint substitutes only TAPOST_* vars; other $variables are nginx runtime vars.
ENV NGINX_ENVSUBST_FILTER="^TAPOST_"
EXPOSE 80 443
