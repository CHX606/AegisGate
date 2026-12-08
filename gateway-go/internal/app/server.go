package app

import (
	"context"
	"errors"
	"log/slog"
	"net"
	"net/http"
	"time"

	"aegisgate/gateway/internal/api"
	"aegisgate/gateway/internal/breaker"
	"aegisgate/gateway/internal/catalog"
	"aegisgate/gateway/internal/config"
	"aegisgate/gateway/internal/mq"
	"aegisgate/gateway/internal/proxy"
)

func Run(ctx context.Context) error {
	c, err := config.Load()
	if err != nil {
		return err
	}
	startup, cancel := context.WithTimeout(ctx, 15*time.Second)
	defer cancel()
	d, err := open(startup, c)
	if err != nil {
		return err
	}
	defer d.close()
	pool := breaker.New(nil, c.Cooldown)
	models, err := catalog.New(startup, d.db, c.EncryptionKey, pool)
	if err != nil {
		return err
	}
	publisher := mq.New(d.redis, c.RabbitURL)
	handler := &api.Handler{Tenants: d.tenants, Quota: d.quota,
		Proxy: proxy.New(pool, c.TTFT), Publisher: publisher,
		DB: d.db, Redis: d.redis, Pool: pool, AdminToken: c.AdminToken, Catalog: models}
	go publisher.Run(ctx)
	go models.Refresh(ctx)
	go d.quota.Recover(ctx)
	go d.tenants.RefreshBloom(ctx, func(err error) { slog.Error("API-key bloom refresh failed", "error", err) })
	server := &http.Server{
		Addr: c.ListenAddr, Handler: handler.Router(), ReadHeaderTimeout: 5 * time.Second,
		ReadTimeout: 10 * time.Second, WriteTimeout: 125 * time.Second, IdleTimeout: 60 * time.Second,
		BaseContext: func(net.Listener) context.Context { return ctx },
	}
	return serve(ctx, server)
}

func serve(ctx context.Context, server *http.Server) error {
	result := make(chan error, 1)
	go func() { result <- server.ListenAndServe() }()
	slog.Info("gateway listening", "address", server.Addr)
	select {
	case err := <-result:
		if errors.Is(err, http.ErrServerClosed) {
			return nil
		}
		return err
	case <-ctx.Done():
		shutdown, cancel := context.WithTimeout(context.Background(), 12*time.Second)
		defer cancel()
		if err := server.Shutdown(shutdown); err != nil {
			server.Close()
			return err
		}
		return nil
	}
}
