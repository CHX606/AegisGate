package breaker

import (
	"sync"
	"time"

	"aegisgate/gateway/internal/config"
)

type bucket struct {
	second   int64
	requests int64
	failures int64
}

type node struct {
	config.Upstream
	currentWeight int
	cooldownUntil time.Time
	lastStatus    int
	window        [60]bucket
}

type Pool struct {
	mu       sync.Mutex
	nodes    []*node
	cooldown time.Duration
}

type Status struct {
	Name          string    `json:"name"`
	Weight        int       `json:"weight"`
	State         string    `json:"state"`
	CooldownUntil time.Time `json:"cooldownUntil,omitempty"`
	Requests60s   int64     `json:"requests60s"`
	Failures60s   int64     `json:"failures60s"`
	LastStatus    int       `json:"lastStatus"`
}

func New(upstreams []config.Upstream, cooldown time.Duration) *Pool {
	p := &Pool{cooldown: cooldown}
	for _, upstream := range upstreams {
		p.nodes = append(p.nodes, &node{Upstream: upstream})
	}
	return p
}

// Next uses smooth weighted round-robin; a request never retries the same node.
func (p *Pool) Next(attempted map[string]bool, allowed map[string]bool) (config.Upstream, bool) {
	p.mu.Lock()
	defer p.mu.Unlock()
	var chosen *node
	total := 0
	now := time.Now()
	for _, candidate := range p.nodes {
		if !allowed[candidate.Name] || attempted[candidate.Name] || now.Before(candidate.cooldownUntil) {
			continue
		}
		candidate.currentWeight += candidate.Weight
		total += candidate.Weight
		if chosen == nil || candidate.currentWeight > chosen.currentWeight {
			chosen = candidate
		}
	}
	if chosen == nil {
		return config.Upstream{}, false
	}
	chosen.currentWeight -= total
	return chosen.Upstream, true
}

// Update retains circuit state for unchanged endpoints while applying live configuration.
func (p *Pool) Update(upstreams []config.Upstream) {
	p.mu.Lock()
	defer p.mu.Unlock()
	previous := make(map[string]*node)
	for _, node := range p.nodes {
		previous[node.Name] = node
	}
	nodes := make([]*node, 0, len(upstreams))
	for _, upstream := range upstreams {
		n := previous[upstream.Name]
		if n == nil || n.URL != upstream.URL {
			n = &node{}
		}
		n.Upstream = upstream
		nodes = append(nodes, n)
	}
	p.nodes = nodes
}

func (p *Pool) Record(name string, failed bool, status int) {
	p.mu.Lock()
	defer p.mu.Unlock()
	now := time.Now()
	for _, n := range p.nodes {
		if n.Name == name {
			n.record(now, failed, status, p.cooldown)
			return
		}
	}
}

func (n *node) record(now time.Time, failed bool, status int, cooldown time.Duration) {
	second := now.Unix()
	b := &n.window[second%60]
	if b.second != second {
		*b = bucket{second: second}
	}
	b.requests++
	n.lastStatus = status
	if failed {
		b.failures++
		n.cooldownUntil = now.Add(cooldown)
		n.currentWeight = 0
	}
}

func (p *Pool) Snapshot() []Status {
	p.mu.Lock()
	defer p.mu.Unlock()
	now := time.Now()
	result := make([]Status, 0, len(p.nodes))
	for _, n := range p.nodes {
		result = append(result, n.snapshot(now))
	}
	return result
}

func (n *node) snapshot(now time.Time) Status {
	s := Status{Name: n.Name, Weight: n.Weight, State: "healthy", LastStatus: n.lastStatus}
	if now.Before(n.cooldownUntil) {
		s.State, s.CooldownUntil = "cooldown", n.cooldownUntil
	}
	for _, b := range n.window {
		if b.second > now.Unix()-60 {
			s.Requests60s += b.requests
			s.Failures60s += b.failures
		}
	}
	return s
}
