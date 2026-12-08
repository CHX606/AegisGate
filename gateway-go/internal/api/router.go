package api

import (
	"context"
	"crypto/sha256"
	"crypto/subtle"
	"database/sql"
	"encoding/hex"
	"errors"
	"log/slog"
	"net/http"
	"sort"
	"strings"
	"time"

	"aegisgate/gateway/internal/breaker"
	"aegisgate/gateway/internal/cache"
	"aegisgate/gateway/internal/catalog"
	"aegisgate/gateway/internal/mq"
	"aegisgate/gateway/internal/proxy"
	"aegisgate/gateway/internal/quota"
	"github.com/gin-gonic/gin"
	"github.com/redis/go-redis/v9"
)

type Handler struct {
	Tenants    *cache.Tenants
	Quota      *quota.Service
	Proxy      *proxy.Service
	Publisher  *mq.Publisher
	DB         *sql.DB
	Redis      *redis.Client
	Pool       *breaker.Pool
	AdminToken string
	Catalog    *catalog.Catalog
}

func (h *Handler) Router() *gin.Engine {
	router := gin.New()
	router.Use(gin.Recovery())
	router.GET("/healthz", func(c *gin.Context) { c.JSON(200, gin.H{"status": "ok"}) })
	router.GET("/readyz", h.ready)
	router.GET("/internal/nodes", h.admin, func(c *gin.Context) { c.JSON(200, h.Pool.Snapshot()) })
	router.POST("/v1/chat/completions", h.authenticate, h.chat)
	router.GET("/v1/models", h.authenticate, h.models)
	return router
}

func (h *Handler) models(c *gin.Context) {
	aliases := h.Catalog.Models()
	sort.Strings(aliases)
	models := make([]gin.H, 0, len(aliases))
	for _, alias := range aliases {
		models = append(models, gin.H{"id": alias, "object": "model", "created": 0, "owned_by": "aegisgate"})
	}
	c.JSON(200, gin.H{"object": "list", "data": models})
}

func (h *Handler) authenticate(c *gin.Context) {
	key, ok := strings.CutPrefix(c.GetHeader("Authorization"), "Bearer ")
	if !ok || len(key) < 1 || len(key) > 256 {
		problem(c, 401, "unauthorized", "provide a valid Bearer API key")
		return
	}
	digest := sha256.Sum256([]byte(key))
	ctx, cancel := context.WithTimeout(c.Request.Context(), 3*time.Second)
	defer cancel()
	tenant, err := h.Tenants.Find(ctx, hex.EncodeToString(digest[:]))
	if errors.Is(err, cache.ErrUnknownKey) {
		problem(c, 401, "unauthorized", "invalid API key")
		return
	}
	if err != nil {
		slog.Error("tenant authentication dependency unavailable", "error", err)
		problem(c, 503, "dependency_unavailable", "authentication temporarily unavailable")
		return
	}
	c.Set("tenant", tenant)
	c.Next()
}

func (h *Handler) admin(c *gin.Context) {
	provided := []byte(c.GetHeader("X-Admin-Token"))
	if subtle.ConstantTimeCompare(provided, []byte(h.AdminToken)) != 1 {
		problem(c, 401, "unauthorized", "invalid admin token")
		return
	}
	c.Next()
}

func (h *Handler) ready(c *gin.Context) {
	ctx, cancel := context.WithTimeout(c.Request.Context(), 2*time.Second)
	defer cancel()
	mysqlOK := h.DB.PingContext(ctx) == nil
	redisOK := h.Redis.Ping(ctx).Err() == nil
	rabbitOK := h.Publisher.Ready()
	status := http.StatusOK
	if !mysqlOK || !redisOK || !rabbitOK {
		status = http.StatusServiceUnavailable
	}
	c.JSON(status, gin.H{"mysql": mysqlOK, "redis": redisOK, "rabbitmq": rabbitOK})
}

func problem(c *gin.Context, status int, code, message string) {
	c.AbortWithStatusJSON(status, gin.H{"error": gin.H{"code": code, "message": message}})
}
