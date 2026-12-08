FROM golang:1.25-alpine AS build
WORKDIR /src
COPY gateway-go/go.mod gateway-go/go.sum ./
RUN go mod download
COPY gateway-go/ ./
RUN CGO_ENABLED=0 go build -mod=readonly -trimpath -ldflags="-s -w" -o /out/gateway ./cmd/gateway

FROM alpine:3.21
RUN apk add --no-cache ca-certificates && adduser -D -u 10001 aegisgate
WORKDIR /app
COPY --from=build /out/gateway /app/gateway
COPY scripts/lua/ /app/scripts/lua/
USER aegisgate
ENV LISTEN_ADDR=:8080 LUA_DIR=/app/scripts/lua GIN_MODE=release
EXPOSE 8080
ENTRYPOINT ["/app/gateway"]
