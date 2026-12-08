package catalog

import (
	"context"
	"database/sql"
	"log/slog"
	"sync"
	"time"

	"aegisgate/gateway/internal/breaker"
	"aegisgate/gateway/internal/config"
)

type Route struct {
	Channel config.Upstream
	Model   string
}

type Model struct {
	Alias       string
	DisplayName string
	InputPrice  string
	OutputPrice string
	Routes      map[string]Route
}

type Catalog struct {
	db     *sql.DB
	secret string
	pool   *breaker.Pool
	mu     sync.RWMutex
	models map[string]Model
}

func New(ctx context.Context, db *sql.DB, secret string, pool *breaker.Pool) (*Catalog, error) {
	c := &Catalog{db: db, secret: secret, pool: pool}
	return c, c.Reload(ctx)
}

func (c *Catalog) Get(alias string) (Model, bool) {
	c.mu.RLock()
	defer c.mu.RUnlock()
	model, ok := c.models[alias]
	return model, ok
}

func (c *Catalog) Models() []string {
	c.mu.RLock()
	defer c.mu.RUnlock()
	aliases := make([]string, 0, len(c.models))
	for alias := range c.models {
		aliases = append(aliases, alias)
	}
	return aliases
}

func (c *Catalog) Reload(ctx context.Context) error {
	channels, err := c.channels(ctx)
	if err != nil {
		return err
	}
	models, err := c.loadModels(ctx, channels)
	if err != nil {
		return err
	}
	upstreams := make([]config.Upstream, 0, len(channels))
	for _, channel := range channels {
		upstreams = append(upstreams, channel)
	}
	c.pool.Update(upstreams)
	c.mu.Lock()
	c.models = models
	c.mu.Unlock()
	return nil
}

func (c *Catalog) Refresh(ctx context.Context) {
	ticker := time.NewTicker(5 * time.Second)
	defer ticker.Stop()
	for {
		select {
		case <-ctx.Done():
			return
		case <-ticker.C:
			refresh, cancel := context.WithTimeout(ctx, 4*time.Second)
			err := c.Reload(refresh)
			cancel()
			if err != nil {
				slog.Error("model catalog refresh failed", "error", err)
			}
		}
	}
}
