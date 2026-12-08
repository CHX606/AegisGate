FROM node:22-alpine AS build
WORKDIR /app
COPY console-web/package*.json ./
RUN npm ci
COPY console-web/ ./
RUN npm run build

FROM nginx:1.28-alpine
COPY console-web/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
HEALTHCHECK --interval=10s --timeout=3s CMD wget -q -O /dev/null http://127.0.0.1/healthz || exit 1
