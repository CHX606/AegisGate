package cache

import (
	"context"
	"database/sql"
	"encoding/json"
	"errors"
	"fmt"
	"math/rand/v2"
	"time"

	"github.com/redis/go-redis/v9"
	"golang.org/x/sync/singleflight"
)

var ErrUnknownKey = errors.New("unknown API key")

type Tenant struct {
	ID           int64  `json:"id"`
	TokenBalance int64  `json:"tokenBalance"`
	QPSLimit     int    `json:"qpsLimit"`
	Version      int    `json:"version"`
	Name         string `json:"name"`
	Enabled      bool   `json:"enabled"`
}

type Tenants struct {
	db     *sql.DB
	redis  *redis.Client
	bloom  *KeyBloom
	flight singleflight.Group
}

func New(ctx context.Context, db *sql.DB, client *redis.Client) (*Tenants, error) {
	t := &Tenants{db: db, redis: client, bloom: &KeyBloom{}}
	return t, t.bloom.Reload(ctx, db)
}

func (t *Tenants) Find(ctx context.Context, hash string) (Tenant, error) {
	if !t.bloom.Contains(hash) {
		return Tenant{}, ErrUnknownKey
	}
	entry, err := t.cached(ctx, hash)
	if !errors.Is(err, redis.Nil) {
		return entry, err
	}
	v, err, _ := t.flight.Do(hash, func() (any, error) {
		return t.rebuild(ctx, hash)
	})
	if err != nil {
		return Tenant{}, err
	}
	return v.(Tenant), nil
}

func (t *Tenants) cached(ctx context.Context, hash string) (Tenant, error) {
	var tenant Tenant
	data, err := t.redis.Get(ctx, "ag:tenant:"+hash).Result()
	if err != nil {
		return tenant, err
	}
	if data == "NULL" {
		return tenant, ErrUnknownKey
	}
	err = json.Unmarshal([]byte(data), &tenant)
	if err == nil && !tenant.Enabled {
		return tenant, redis.Nil
	}
	if err == nil && (tenant.ID < 1 || tenant.QPSLimit < 1) {
		err = errors.New("invalid cached tenant")
	}
	return tenant, err
}

func (t *Tenants) rebuild(ctx context.Context, hash string) (Tenant, error) {
	if tenant, err := t.cached(ctx, hash); !errors.Is(err, redis.Nil) {
		return tenant, err
	}
	var tenant Tenant
	err := t.db.QueryRowContext(ctx,
		`SELECT id, token_balance, qps_limit, version, name, enabled FROM t_tenant_account
		WHERE api_key_hash=? AND enabled=TRUE`,
		hash).Scan(&tenant.ID, &tenant.TokenBalance, &tenant.QPSLimit, &tenant.Version, &tenant.Name, &tenant.Enabled)
	if errors.Is(err, sql.ErrNoRows) {
		return tenant, t.cacheMissing(ctx, hash)
	}
	if err != nil {
		return tenant, err
	}
	if tenant.ID < 1 || tenant.QPSLimit < 1 {
		return tenant, fmt.Errorf("tenant %d has invalid configuration", tenant.ID)
	}
	data, err := json.Marshal(tenant)
	if err != nil {
		return tenant, err
	}
	ttl := time.Duration(4000+rand.IntN(1000)) * time.Millisecond
	return tenant, t.redis.Set(ctx, "ag:tenant:"+hash, data, ttl).Err()
}

func (t *Tenants) cacheMissing(ctx context.Context, hash string) error {
	if err := t.redis.Set(ctx, "ag:tenant:"+hash, "NULL", 5*time.Second).Err(); err != nil {
		return err
	}
	return ErrUnknownKey
}

func (t *Tenants) Balance(ctx context.Context, id int64) (int64, error) {
	var balance int64
	err := t.db.QueryRowContext(ctx, "SELECT token_balance FROM t_tenant_account WHERE id=?", id).Scan(&balance)
	return balance, err
}

func (t *Tenants) RefreshBloom(ctx context.Context, report func(error)) {
	ticker := time.NewTicker(5 * time.Second)
	defer ticker.Stop()
	for {
		select {
		case <-ctx.Done():
			return
		case <-ticker.C:
			refresh, cancel := context.WithTimeout(ctx, 4*time.Second)
			err := t.bloom.Reload(refresh, t.db)
			cancel()
			if err != nil {
				report(err)
			}
		}
	}
}
