package quota

import (
	"context"
	"encoding/json"
	"fmt"
	"log/slog"
	"strconv"
	"strings"
	"time"

	"aegisgate/gateway/internal/billing"
	"github.com/redis/go-redis/v9"
)

func (s *Service) Recover(ctx context.Context) {
	ticker := time.NewTicker(5 * time.Second)
	defer ticker.Stop()
	for {
		select {
		case <-ctx.Done():
			return
		case <-ticker.C:
			run, cancel := context.WithTimeout(ctx, 4*time.Second)
			err := s.recoverExpired(run)
			cancel()
			if err != nil {
				slog.Error("reservation recovery failed", "error", err)
			}
		}
	}
}

func (s *Service) recoverExpired(ctx context.Context) error {
	now, err := s.client.Time(ctx).Result()
	if err != nil {
		return err
	}
	members, err := s.client.ZRangeByScore(ctx, pendingKey, &redis.ZRangeBy{
		Min: "-inf", Max: strconv.FormatInt(now.UnixMilli(), 10), Count: 100,
	}).Result()
	if err != nil {
		return err
	}
	for _, member := range members {
		if err := s.recoverOne(ctx, member); err != nil {
			return err
		}
	}
	return nil
}

func (s *Service) recoverOne(ctx context.Context, member string) error {
	tenant, requestID, ok := strings.Cut(member, ":")
	tenantID, err := strconv.ParseInt(tenant, 10, 64)
	if err != nil || !ok {
		return fmt.Errorf("invalid recovery index member %q", member)
	}
	r := Reservation{TenantID: tenantID, RequestID: requestID}
	payload, err := s.client.HGet(ctx, r.key(), "recoveryEvent").Bytes()
	if err != nil {
		return fmt.Errorf("recovery reservation unavailable: %w", err)
	}
	var event billing.Event
	if err := json.Unmarshal(payload, &event); err != nil {
		return err
	}
	if err := s.Settle(ctx, r, event); err != nil {
		return err
	}
	slog.Warn("charged expired reservation at reserved ceiling; reconcile provider usage",
		"request_id", requestID, "tenant_id", tenantID, "tokens", event.ConsumeTokens)
	return nil
}
