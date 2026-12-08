package cache

import (
	"context"
	"encoding/json"
	"errors"
	"testing"
	"time"

	"github.com/DATA-DOG/go-sqlmock"
	"github.com/alicebob/miniredis/v2"
	"github.com/redis/go-redis/v9"
)

func TestDisabledTenantCannotUseStaleMetadataAfterTTL(t *testing.T) {
	db, mock, err := sqlmock.New()
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()
	mock.ExpectQuery("SELECT api_key_hash").WillReturnRows(sqlmock.NewRows([]string{"api_key_hash"}).AddRow("existing"))
	server := miniredis.RunT(t)
	client := redis.NewClient(&redis.Options{Addr: server.Addr()})
	defer client.Close()
	tenants, err := New(context.Background(), db, client)
	if err != nil {
		t.Fatal(err)
	}
	encoded, _ := json.Marshal(Tenant{ID: 1, QPSLimit: 10, Enabled: true})
	server.Set("ag:tenant:existing", string(encoded))
	server.SetTTL("ag:tenant:existing", 5*time.Second)
	if _, err := tenants.Find(context.Background(), "existing"); err != nil {
		t.Fatal(err)
	}
	server.FastForward(6 * time.Second)
	mock.ExpectQuery("SELECT id, token_balance").WithArgs("existing").WillReturnRows(sqlmock.NewRows([]string{"id", "token_balance", "qps_limit", "version", "name", "enabled"}))
	if _, err := tenants.Find(context.Background(), "existing"); !errors.Is(err, ErrUnknownKey) {
		t.Fatalf("disabled tenant authenticated: %v", err)
	}
	if err := mock.ExpectationsWereMet(); err != nil {
		t.Fatal(err)
	}
}

func TestNewKeyBecomesAvailableAfterBloomRefresh(t *testing.T) {
	db, mock, err := sqlmock.New()
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()
	mock.ExpectQuery("SELECT api_key_hash").WillReturnRows(sqlmock.NewRows([]string{"api_key_hash"}))
	server := miniredis.RunT(t)
	client := redis.NewClient(&redis.Options{Addr: server.Addr()})
	defer client.Close()
	tenants, err := New(context.Background(), db, client)
	if err != nil {
		t.Fatal(err)
	}
	if _, err := tenants.Find(context.Background(), "new-key"); !errors.Is(err, ErrUnknownKey) {
		t.Fatal(err)
	}
	mock.ExpectQuery("SELECT api_key_hash").WillReturnRows(sqlmock.NewRows([]string{"api_key_hash"}).AddRow("new-key"))
	if err := tenants.bloom.Reload(context.Background(), db); err != nil {
		t.Fatal(err)
	}
	mock.ExpectQuery("SELECT id, token_balance").WithArgs("new-key").WillReturnRows(sqlmock.NewRows([]string{"id", "token_balance", "qps_limit", "version", "name", "enabled"}).AddRow(2, 1000, 10, 0, "new", true))
	tenant, err := tenants.Find(context.Background(), "new-key")
	if err != nil || tenant.ID != 2 {
		t.Fatalf("new key rejected: %+v %v", tenant, err)
	}
	if err := mock.ExpectationsWereMet(); err != nil {
		t.Fatal(err)
	}
}
