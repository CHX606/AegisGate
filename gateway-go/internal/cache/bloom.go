package cache

import (
	"context"
	"database/sql"
	"sync"

	"github.com/bits-and-blooms/bloom/v3"
)

type KeyBloom struct {
	mu     sync.RWMutex
	filter *bloom.BloomFilter
}

func (b *KeyBloom) Contains(hash string) bool {
	b.mu.RLock()
	defer b.mu.RUnlock()
	return b.filter != nil && b.filter.TestString(hash)
}

func (b *KeyBloom) Reload(ctx context.Context, db *sql.DB) error {
	rows, err := db.QueryContext(ctx, "SELECT api_key_hash FROM t_tenant_account WHERE enabled=TRUE")
	if err != nil {
		return err
	}
	defer rows.Close()
	keys := make([]string, 0, 1024)
	for rows.Next() {
		var key string
		if err := rows.Scan(&key); err != nil {
			return err
		}
		keys = append(keys, key)
	}
	if err := rows.Err(); err != nil {
		return err
	}
	filter := bloom.NewWithEstimates(uint(max(len(keys), 1000)), 0.001)
	for _, key := range keys {
		filter.AddString(key)
	}
	b.mu.Lock()
	b.filter = filter
	b.mu.Unlock()
	return nil
}
