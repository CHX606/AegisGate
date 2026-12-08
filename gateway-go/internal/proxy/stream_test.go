package proxy

import (
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"aegisgate/gateway/internal/breaker"
	"aegisgate/gateway/internal/catalog"
	"aegisgate/gateway/internal/config"
)

func testRequest(stream bool) Request {
	payload := fmt.Sprintf(`{"model":"public-alias","messages":[{"role":"user","content":"hello"}],"stream":%t,"max_tokens":16}`, stream)
	return Request{Model: "public-alias", Stream: stream, Payload: []byte(payload), MaxTokens: 16}
}

func testService(ttft time.Duration, channels ...config.Upstream) (*Service, catalog.Model) {
	model := catalog.Model{Alias: "public-alias", Routes: make(map[string]catalog.Route)}
	for _, channel := range channels {
		model.Routes[channel.Name] = catalog.Route{Channel: channel, Model: "provider-model"}
	}
	return New(breaker.New(channels, time.Second), ttft), model
}

func completeSSE(w http.ResponseWriter) {
	w.Header().Set("Content-Type", "text/event-stream")
	fmt.Fprint(w, "data: {\"model\":\"provider-model\",\"choices\":[{\"delta\":{\"content\":\"hello\"}}]}\n\n")
	fmt.Fprint(w, "data: {\"model\":\"provider-model\",\"choices\":[],\"usage\":{\"prompt_tokens\":5,\"completion_tokens\":16,\"total_tokens\":21}}\n\n")
	fmt.Fprint(w, "data: [DONE]\n\n")
}

func TestStreamMapsAliasesAndUsesChannelSecret(t *testing.T) {
	upstream := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Header.Get("Authorization") != "Bearer channel-secret" {
			t.Error("channel credential not sent")
		}
		var body map[string]any
		if err := json.NewDecoder(r.Body).Decode(&body); err != nil {
			t.Error(err)
		}
		if body["model"] != "provider-model" {
			t.Error("public alias leaked upstream")
		}
		completeSSE(w)
	}))
	defer upstream.Close()
	service, model := testService(time.Second, config.Upstream{Name: "primary", URL: upstream.URL, Weight: 1, APIKey: "channel-secret"})
	response := httptest.NewRecorder()
	result := service.Forward(context.Background(), response, testRequest(true), model)
	if result.Error != nil || !result.Usage.Valid || result.Usage.Total != 21 {
		t.Fatalf("bad result: %+v", result)
	}
	if strings.Contains(response.Body.String(), "provider-model") || !strings.Contains(response.Body.String(), "public-alias") {
		t.Fatal("response alias not normalized")
	}
	if strings.Contains(response.Body.String(), "channel-secret") {
		t.Fatal("channel secret leaked")
	}
}

func TestFallbackOn429AndBodyTTFT(t *testing.T) {
	for _, slowBody := range []bool{false, true} {
		t.Run(fmt.Sprint(slowBody), func(t *testing.T) {
			primary := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
				if !slowBody {
					w.WriteHeader(429)
					return
				}
				w.Header().Set("Content-Type", "text/event-stream")
				w.WriteHeader(200)
				w.(http.Flusher).Flush()
				<-r.Context().Done()
			}))
			defer primary.Close()
			backup := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { completeSSE(w) }))
			defer backup.Close()
			service, model := testService(50*time.Millisecond,
				config.Upstream{Name: "primary", URL: primary.URL, Weight: 100}, config.Upstream{Name: "backup", URL: backup.URL, Weight: 1})
			result := service.Forward(context.Background(), httptest.NewRecorder(), testRequest(true), model)
			if result.Error != nil || !result.Fallback || result.Node != "backup" {
				t.Fatalf("fallback failed: %+v", result)
			}
			if slowBody && result.TTFTMs < 40 {
				t.Fatal("TTFT omitted failed primary wait")
			}
			if service.pool.Snapshot()[0].State != "cooldown" {
				t.Fatal("primary not isolated")
			}
		})
	}
}

func TestNeverFallsBackAfterContent(t *testing.T) {
	var backupCalls atomic.Int64
	primary := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "text/event-stream")
		fmt.Fprint(w, "data: {\"choices\":[{\"delta\":{\"content\":\"partial\"}}]}\n\n")
		w.(http.Flusher).Flush()
	}))
	defer primary.Close()
	backup := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { backupCalls.Add(1); completeSSE(w) }))
	defer backup.Close()
	service, model := testService(time.Second, config.Upstream{Name: "primary", URL: primary.URL, Weight: 100}, config.Upstream{Name: "backup", URL: backup.URL, Weight: 1})
	result := service.Forward(context.Background(), httptest.NewRecorder(), testRequest(true), model)
	if result.Error == nil || !result.Started || backupCalls.Load() != 0 {
		t.Fatalf("partial stream replayed: %+v", result)
	}
}

func TestClientCancellationReachesUpstream(t *testing.T) {
	cancelled := make(chan struct{})
	upstream := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "text/event-stream")
		fmt.Fprint(w, "data: {\"choices\":[{\"delta\":{\"content\":\"hello\"}}]}\n\n")
		w.(http.Flusher).Flush()
		<-r.Context().Done()
		close(cancelled)
	}))
	defer upstream.Close()
	service, model := testService(time.Second, config.Upstream{Name: "primary", URL: upstream.URL, Weight: 1})
	ctx, cancel := context.WithTimeout(context.Background(), 100*time.Millisecond)
	defer cancel()
	result := service.Forward(ctx, httptest.NewRecorder(), testRequest(true), model)
	if result.Error == nil || !result.Started {
		t.Fatalf("cancellation ignored: %+v", result)
	}
	select {
	case <-cancelled:
	case <-time.After(time.Second):
		t.Fatal("upstream not cancelled")
	}
}

func TestJSONCompletionAliasAndUsage(t *testing.T) {
	upstream := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		fmt.Fprint(w, `{"model":"provider-model","choices":[{"message":{"role":"assistant","content":"hello"}}],"usage":{"prompt_tokens":5,"completion_tokens":16,"total_tokens":21}}`)
	}))
	defer upstream.Close()
	service, model := testService(time.Second, config.Upstream{Name: "primary", URL: upstream.URL, Weight: 1})
	response := httptest.NewRecorder()
	result := service.Forward(context.Background(), response, testRequest(false), model)
	if result.Error != nil || !result.Usage.Valid {
		t.Fatalf("JSON completion failed: %+v", result)
	}
	var body map[string]any
	if err := json.Unmarshal(response.Body.Bytes(), &body); err != nil || body["model"] != "public-alias" {
		t.Fatal("JSON alias not normalized")
	}
}
