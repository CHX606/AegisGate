package api

import (
	"context"
	"log/slog"
	"time"

	"aegisgate/gateway/internal/billing"
	"aegisgate/gateway/internal/proxy"
	"aegisgate/gateway/internal/quota"
)

func outcome(event billing.Event, result proxy.Result, started time.Time, cancelled error) billing.Event {
	event.UpstreamNode, event.UpstreamModel = result.Node, result.UpstreamModel
	if event.UpstreamNode == "" {
		event.UpstreamNode = "none"
	}
	if event.UpstreamModel == "" {
		event.UpstreamModel = "unknown"
	}
	event.FallbackTriggered, event.HTTPStatus = result.Fallback, result.Status
	event.LatencyMs, event.TTFTMs = time.Since(started).Milliseconds(), result.TTFTMs
	event.Status = "SUCCESS"
	if !result.Started {
		event.PromptTokens, event.CompletionTokens = 0, 0
	}
	if result.Started && result.Usage.Valid {
		event.PromptTokens, event.CompletionTokens = result.Usage.Prompt, result.Usage.Completion
	}
	if result.Started && !result.Usage.Valid {
		event.ErrorCode = "usage_estimated"
	}
	if result.Error != nil {
		event.Status, event.ErrorCode = "FAILED", "upstream_unavailable"
		if result.Started {
			event.Status, event.ErrorCode = "INCOMPLETE", "stream_interrupted"
		}
	}
	if cancelled != nil {
		event.Status, event.ErrorCode = "CANCELLED", "client_cancelled"
	}
	if event.HTTPStatus == 0 {
		event.HTTPStatus = 500
	}
	return event
}

func (h *Handler) settle(reservation quota.Reservation, event billing.Event, result proxy.Result,
	started time.Time, cancelled error) {
	event = outcome(event, result, started, cancelled)
	if err := event.Price(); err != nil {
		slog.Error("usage price failed; reservation recovery retained", "request_id", event.RequestID, "error", err)
		return
	}
	if event.ConsumeTokens > reservation.Amount {
		slog.Warn("provider usage exceeded reservation", "request_id", event.RequestID,
			"reserved", reservation.Amount, "actual", event.ConsumeTokens)
	}
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	if err := h.retrySettlement(ctx, reservation, event); err != nil {
		slog.Error("settlement unavailable; recovery retained", "request_id", event.RequestID, "error", err)
	}
}

func (h *Handler) retrySettlement(ctx context.Context, reservation quota.Reservation, event billing.Event) error {
	var err error
	for attempt := 0; attempt < 3; attempt++ {
		if err = h.Quota.Settle(ctx, reservation, event); err == nil {
			return nil
		}
		select {
		case <-ctx.Done():
			return err
		case <-time.After(500 * time.Millisecond):
		}
	}
	return err
}
