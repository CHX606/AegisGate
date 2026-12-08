package api

import (
	"context"
	"errors"
	"log/slog"
	"time"

	"aegisgate/gateway/internal/billing"
	"aegisgate/gateway/internal/cache"
	"aegisgate/gateway/internal/catalog"
	"aegisgate/gateway/internal/proxy"
	"aegisgate/gateway/internal/quota"
	"github.com/gin-gonic/gin"
	"github.com/google/uuid"
)

func (h *Handler) chat(c *gin.Context) {
	started := time.Now()
	requestID := uuid.NewString()
	c.Header("X-Request-ID", requestID)
	request, err := proxy.Parse(c.Writer, c.Request)
	if err != nil {
		problem(c, 400, "invalid_request", err.Error())
		return
	}
	tenant := c.MustGet("tenant").(cache.Tenant)
	model, found := h.Catalog.Get(request.Model)
	event := requestEvent(requestID, tenant.ID, request, model)
	if !found {
		h.rejected(c, event, 404, "model_not_found")
		return
	}
	if !h.Publisher.Ready() {
		h.rejected(c, event, 503, "billing_unavailable")
		return
	}
	reservation, err := h.reserve(c, tenant, event, request.Reserve)
	if err != nil {
		return
	}
	var result proxy.Result
	defer func() { h.settle(reservation, event, result, started, c.Request.Context().Err()) }()
	ctx, cancel := context.WithTimeout(c.Request.Context(), quota.MaxStreamDuration)
	defer cancel()
	result = h.Proxy.Forward(ctx, c.Writer, request, model)
	if result.Error != nil {
		h.streamFailure(c, requestID, result)
	}
}

func requestEvent(id string, tenantID int64, request proxy.Request, model catalog.Model) billing.Event {
	input, output := model.InputPrice, model.OutputPrice
	if input == "" {
		input = "0"
	}
	if output == "" {
		output = "0"
	}
	return billing.Event{RequestID: id, TenantID: tenantID, ModelName: request.Model,
		InputPrice: input, OutputPrice: output, Currency: "USD", Status: "FAILED", HTTPStatus: 500,
		UpstreamNode: "none", UpstreamModel: "unknown",
		PromptTokens: request.Reserve - request.MaxTokens, CompletionTokens: request.MaxTokens}
}

func (h *Handler) reserve(c *gin.Context, tenant cache.Tenant, event billing.Event, amount int64) (quota.Reservation, error) {
	ctx, cancel := context.WithTimeout(c.Request.Context(), 3*time.Second)
	defer cancel()
	reservation, err := h.Quota.Reserve(ctx, tenant, event, amount)
	switch {
	case errors.Is(err, quota.ErrRateLimited):
		c.Header("Retry-After", "1")
		h.rejected(c, event, 429, "rate_limited")
	case errors.Is(err, quota.ErrInsufficient):
		h.rejected(c, event, 402, "insufficient_balance")
	case err != nil:
		slog.Error("quota reservation uncertain", "request_id", event.RequestID, "error", err)
		problem(c, 503, "quota_unavailable", "quota temporarily unavailable")
	}
	return reservation, err
}

func (h *Handler) rejected(c *gin.Context, event billing.Event, status int, code string) {
	event.HTTPStatus, event.ErrorCode = status, code
	event.PromptTokens, event.CompletionTokens = 0, 0
	ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
	defer cancel()
	if err := h.Quota.Record(ctx, event); err != nil {
		slog.Error("request failure log unavailable", "request_id", event.RequestID, "error", err)
	}
	problem(c, status, code, code)
}

func (h *Handler) streamFailure(c *gin.Context, requestID string, result proxy.Result) {
	slog.Warn("completion failed", "request_id", requestID, "node", result.Node, "started", result.Started)
	if !result.Started {
		problem(c, result.Status, "upstream_unavailable", "upstream could not complete this request")
		return
	}
	if c.Request.Context().Err() != nil || c.Writer.Header().Get("Content-Type") != "text/event-stream" {
		return
	}
	_, err := c.Writer.WriteString("event: error\ndata: {\"error\":{\"code\":\"stream_interrupted\"}}\n\n")
	if err != nil {
		return
	}
	c.Writer.Flush()
}
