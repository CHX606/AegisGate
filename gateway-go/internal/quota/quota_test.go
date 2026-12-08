package quota

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"aegisgate/gateway/internal/billing"
	"aegisgate/gateway/internal/cache"
	"github.com/DATA-DOG/go-sqlmock"
	"github.com/alicebob/miniredis/v2"
	"github.com/redis/go-redis/v9"
)

func quotaFixture(t *testing.T) (*Service, *miniredis.Miniredis, *redis.Client) {
	t.Helper()
	server := miniredis.RunT(t)
	client := redis.NewClient(&redis.Options{Addr: server.Addr()})
	t.Cleanup(func() { client.Close() })
	server.Set("ag:{tenant:1}:balance", "100")
	server.Set("ag:{tenant:1}:initialized", "1")
	service, err := New(client, nil, "../../../scripts/lua")
	if err != nil {
		t.Fatal(err)
	}
	return service, server, client
}

func usageEvent(id string) billing.Event {
	return billing.Event{RequestID: id, TenantID: 1, ModelName: "alias", InputPrice: "1", OutputPrice: "2", PromptTokens: 5, CompletionTokens: 5,
		UpstreamNode: "node", UpstreamModel: "provider", Status: "SUCCESS", HTTPStatus: 200}
}

func TestConcurrentReservationsDoNotOverdrawAndSettlementIsIdempotent(t *testing.T) {
	service, server, client := quotaFixture(t)
	var admitted atomic.Int64
	var group sync.WaitGroup
	results := make(chan Reservation, 50)
	for i := 0; i < 50; i++ {
		group.Add(1)
		go func(i int) {
			defer group.Done()
			r, err := service.Reserve(context.Background(), cache.Tenant{ID: 1, QPSLimit: 1000}, usageEvent(fmt.Sprint(i)), 10)
			if err == nil {
				admitted.Add(1)
				results <- r
				return
			}
			if !errors.Is(err, ErrInsufficient) {
				t.Errorf("unexpected reservation error: %v", err)
			}
		}(i)
	}
	group.Wait()
	close(results)
	if admitted.Load() != 10 {
		t.Fatalf("admitted %d; want 10", admitted.Load())
	}
	if balance, _ := server.Get("ag:{tenant:1}:balance"); balance != "0" {
		t.Fatalf("overdraw balance=%s", balance)
	}
	reservation := <-results
	event := usageEvent(reservation.RequestID)
	event.PromptTokens, event.CompletionTokens = 3, 5
	for i := 0; i < 2; i++ {
		if err := service.Settle(context.Background(), reservation, event); err != nil {
			t.Fatal(err)
		}
	}
	if balance, _ := server.Get("ag:{tenant:1}:balance"); balance != "2" {
		t.Fatalf("refund duplicated: %s", balance)
	}
	if count := client.XLen(context.Background(), StreamKey).Val(); count != 1 {
		t.Fatalf("outbox has %d copies", count)
	}
}

func TestRecoveryKeepsOriginalPricingSnapshot(t *testing.T) {
	service, server, client := quotaFixture(t)
	now := time.Now()
	server.SetTime(now)
	event := usageEvent("recover")
	event.InputPrice, event.OutputPrice = "3", "7"
	if _, err := service.Reserve(context.Background(), cache.Tenant{ID: 1, QPSLimit: 100}, event, 10); err != nil {
		t.Fatal(err)
	}
	server.SetTime(now.Add(151 * time.Second))
	if err := service.recoverExpired(context.Background()); err != nil {
		t.Fatal(err)
	}
	rows, err := client.XRange(context.Background(), StreamKey, "-", "+").Result()
	if err != nil || len(rows) != 1 {
		t.Fatalf("bad recovery rows: %+v %v", rows, err)
	}
	var recovered billing.Event
	if err := json.Unmarshal([]byte(rows[0].Values["payload"].(string)), &recovered); err != nil {
		t.Fatal(err)
	}
	if recovered.Status != "RECOVERED" || recovered.CostAmount != "0.000050" || recovered.InputPrice != "3" {
		t.Fatalf("pricing lost: %+v", recovered)
	}
}

func TestReserveLazyInitializesMissingBalanceFromDatabase(t *testing.T) {
	db, mock, err := sqlmock.New()
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()
	mock.ExpectQuery("SELECT api_key_hash").WillReturnRows(sqlmock.NewRows([]string{"api_key_hash"}))
	server := miniredis.RunT(t)
	client := redis.NewClient(&redis.Options{Addr: server.Addr()})
	defer client.Close()
	tenants, err := cache.New(context.Background(), db, client)
	if err != nil {
		t.Fatal(err)
	}
	service, err := New(client, tenants, "../../../scripts/lua")
	if err != nil {
		t.Fatal(err)
	}
	mock.ExpectQuery("SELECT token_balance FROM t_tenant_account WHERE id=\\?").
		WithArgs(int64(7)).
		WillReturnRows(sqlmock.NewRows([]string{"token_balance"}).AddRow(50))
	if _, err := service.Reserve(context.Background(), cache.Tenant{ID: 7, QPSLimit: 10}, usageEvent("lazy"), 15); err != nil {
		t.Fatal(err)
	}
	if balance, _ := server.Get("ag:{tenant:7}:balance"); balance != "35" {
		t.Fatalf("lazy balance=%s; want 35", balance)
	}
	if err := mock.ExpectationsWereMet(); err != nil {
		t.Fatal(err)
	}
}
