package quota

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strconv"
	"time"

	"aegisgate/gateway/internal/billing"
	"aegisgate/gateway/internal/cache"
	"github.com/redis/go-redis/v9"
)

const StreamKey = "ag:billing:outbox"
const pendingKey = "ag:billing:pending"
const MaxStreamDuration = 2 * time.Minute
const recoveryLease = MaxStreamDuration + 30*time.Second

var ErrRateLimited = errors.New("request window limit reached")
var ErrInsufficient = errors.New("insufficient token balance")

type Reservation struct {
	TenantID  int64
	RequestID string
	Amount    int64
}

type Service struct {
	client     *redis.Client
	tenants    *cache.Tenants
	initialize *redis.Script
	reserve    *redis.Script
	settle     *redis.Script
}

func New(client *redis.Client, tenants *cache.Tenants, dir string) (*Service, error) {
	s := &Service{client: client, tenants: tenants}
	files := map[string]**redis.Script{
		"initialize_balance.lua": &s.initialize,
		"rate_limit_deduct.lua":  &s.reserve,
		"settle_reservation.lua": &s.settle,
	}
	for name, target := range files {
		data, err := os.ReadFile(filepath.Join(dir, name))
		if err != nil {
			return nil, fmt.Errorf("load %s: %w", name, err)
		}
		*target = redis.NewScript(string(data))
	}
	return s, nil
}

func (s *Service) Reserve(ctx context.Context, tenant cache.Tenant, event billing.Event, amount int64) (Reservation, error) {
	r := Reservation{TenantID: tenant.ID, RequestID: event.RequestID, Amount: amount}
	payload, err := recoveryPayload(event, amount)
	if err != nil {
		return r, err
	}
	code, err := s.runReserve(ctx, tenant, r, amount, payload)
	if err == nil && code == -4 {
		if err = s.ensureBalance(ctx, tenant.ID); err != nil {
			return r, err
		}
		code, err = s.runReserve(ctx, tenant, r, amount, payload)
	}
	if err != nil {
		return r, err
	}
	return r, reserveError(code)
}

func recoveryPayload(event billing.Event, amount int64) ([]byte, error) {
	if event.PromptTokens+event.CompletionTokens != amount {
		event.PromptTokens, event.CompletionTokens = amount, 0
	}
	event.UpstreamNode = "recovery-unknown"
	event.UpstreamModel, event.Status = "unknown", "RECOVERED"
	event.HTTPStatus, event.ErrorCode, event.LatencyMs = 500, "reservation_recovered", recoveryLease.Milliseconds()
	if err := event.Price(); err != nil {
		return nil, err
	}
	return json.Marshal(event)
}

func (s *Service) runReserve(ctx context.Context, tenant cache.Tenant, r Reservation, amount int64, payload []byte) (int64, error) {
	keys := []string{r.prefix() + ":rate", r.prefix() + ":balance", r.key(), pendingKey}
	return s.reserve.Run(ctx, s.client, keys,
		1000, tenant.QPSLimit, amount, r.RequestID, recoveryLease.Milliseconds(), payload, r.member()).Int64()
}

func reserveError(code int64) error {
	switch code {
	case 0:
		return nil
	case -1:
		return ErrRateLimited
	case -2:
		return ErrInsufficient
	default:
		return fmt.Errorf("reservation failed with code %d", code)
	}
}

func (s *Service) Settle(ctx context.Context, r Reservation, event billing.Event) error {
	if err := event.Price(); err != nil {
		return err
	}
	payload, err := json.Marshal(event)
	if err != nil {
		return err
	}
	keys := []string{r.prefix() + ":balance", r.key(), StreamKey, pendingKey}
	code, err := s.settle.Run(ctx, s.client, keys, payload, event.ConsumeTokens, r.member(), 7*24*3600).Int64()
	if err != nil {
		return err
	}
	if code < 0 {
		return fmt.Errorf("reservation %s missing during settlement", r.RequestID)
	}
	return nil
}

// Record writes zero-charge failures that did not create a quota reservation.
func (s *Service) Record(ctx context.Context, event billing.Event) error {
	if err := event.Price(); err != nil {
		return err
	}
	payload, err := json.Marshal(event)
	if err != nil {
		return err
	}
	return s.client.XAdd(ctx, &redis.XAddArgs{Stream: StreamKey,
		Values: map[string]any{"payload": string(payload)}}).Err()
}

func (s *Service) ensureBalance(ctx context.Context, tenantID int64) error {
	prefix := "ag:{tenant:" + strconv.FormatInt(tenantID, 10) + "}"
	exists, err := s.client.Exists(ctx, prefix+":balance").Result()
	if err != nil || exists == 1 {
		return err
	}
	balance, err := s.tenants.Balance(ctx, tenantID)
	if err != nil {
		return err
	}
	code, err := s.initialize.Run(ctx, s.client,
		[]string{prefix + ":balance", prefix + ":initialized"}, balance).Int64()
	if err != nil {
		return err
	}
	if code != 0 {
		return errors.New("initialized Redis balance is missing; reconcile before restoring")
	}
	return nil
}

func (r Reservation) prefix() string {
	return "ag:{tenant:" + strconv.FormatInt(r.TenantID, 10) + "}"
}

func (r Reservation) key() string    { return r.prefix() + ":reservation:" + r.RequestID }
func (r Reservation) member() string { return strconv.FormatInt(r.TenantID, 10) + ":" + r.RequestID }
