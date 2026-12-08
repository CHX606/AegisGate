package breaker

import (
	"aegisgate/gateway/internal/config"
	"sync"
	"testing"
	"time"
)

func TestRefreshPreservesCooldownAndFiltersAliasRoutes(t *testing.T) {
	nodes := []config.Upstream{{Name: "first", URL: "http://first", Weight: 100}, {Name: "second", URL: "http://second", Weight: 1}}
	pool := New(nodes, time.Minute)
	pool.Record("first", true, 429)
	pool.Update(nodes)
	if pool.Snapshot()[0].State != "cooldown" {
		t.Fatal("refresh reset cooldown")
	}
	_, found := pool.Next(map[string]bool{}, map[string]bool{"first": true})
	if found {
		t.Fatal("used unrelated alias route")
	}
	node, found := pool.Next(map[string]bool{}, map[string]bool{"second": true})
	if !found || node.Name != "second" {
		t.Fatal("healthy configured route unavailable")
	}
}

func TestConcurrentSelectionRefreshAndSnapshots(t *testing.T) {
	nodes := []config.Upstream{{Name: "one", URL: "http://one", Weight: 5}, {Name: "two", URL: "http://two", Weight: 1}}
	pool := New(nodes, time.Second)
	var wait sync.WaitGroup
	for i := 0; i < 12; i++ {
		wait.Add(1)
		go func() {
			defer wait.Done()
			for j := 0; j < 200; j++ {
				pool.Next(map[string]bool{}, map[string]bool{"one": true, "two": true})
				pool.Update(nodes)
				pool.Record("one", false, 200)
				pool.Snapshot()
			}
		}()
	}
	wait.Wait()
}
