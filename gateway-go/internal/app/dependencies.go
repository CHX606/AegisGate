package app

import (
	"context"
	"database/sql"
	"time"

	"aegisgate/gateway/internal/cache"
	"aegisgate/gateway/internal/config"
	"aegisgate/gateway/internal/quota"
	_ "github.com/go-sql-driver/mysql"
	"github.com/redis/go-redis/v9"
)

type dependencies struct {
	db      *sql.DB
	redis   *redis.Client
	tenants *cache.Tenants
	quota   *quota.Service
}

func open(ctx context.Context, c config.Config) (*dependencies, error) {
	db, err := sql.Open("mysql", c.MySQLDSN)
	if err != nil {
		return nil, err
	}
	db.SetMaxOpenConns(25)
	db.SetMaxIdleConns(10)
	db.SetConnMaxLifetime(5 * time.Minute)
	d := &dependencies{db: db, redis: redis.NewClient(&redis.Options{
		Addr: c.RedisAddr, DialTimeout: 3 * time.Second,
		ReadTimeout: 3 * time.Second, WriteTimeout: 3 * time.Second,
	})}
	if err := d.initialize(ctx, c.LuaDir); err != nil {
		d.close()
		return nil, err
	}
	return d, nil
}

func (d *dependencies) initialize(ctx context.Context, luaDir string) error {
	if err := d.db.PingContext(ctx); err != nil {
		return err
	}
	if err := d.redis.Ping(ctx).Err(); err != nil {
		return err
	}
	var err error
	if d.tenants, err = cache.New(ctx, d.db, d.redis); err != nil {
		return err
	}
	d.quota, err = quota.New(d.redis, d.tenants, luaDir)
	return err
}

func (d *dependencies) close() {
	d.redis.Close()
	d.db.Close()
}
