package proxy

import (
	"bytes"
	"context"
	"errors"
	"fmt"
	"mime"
	"net"
	"net/http"
	"strings"
	"time"

	"aegisgate/gateway/internal/breaker"
	"aegisgate/gateway/internal/config"
)

type Service struct {
	client     *http.Client
	jsonClient *http.Client
	pool       *breaker.Pool
	ttft       time.Duration
}

type bufferedEvent struct {
	event   Event
	details Details
}

type attempt struct {
	response *http.Response
	reader   *EventReader
	prefix   []bufferedEvent
	cancel   context.CancelFunc
}

type Failure struct {
	Status int
	Retry  bool
	Cause  error
}

func (f *Failure) Error() string { return f.Cause.Error() }

func New(pool *breaker.Pool, ttft time.Duration) *Service {
	transport := &http.Transport{
		Proxy:        http.ProxyFromEnvironment,
		DialContext:  (&net.Dialer{Timeout: ttft, KeepAlive: 30 * time.Second}).DialContext,
		MaxIdleConns: 100, MaxIdleConnsPerHost: 32, IdleConnTimeout: 90 * time.Second,
		TLSHandshakeTimeout: ttft, ResponseHeaderTimeout: ttft, DisableCompression: true,
	}
	client := &http.Client{Transport: transport, CheckRedirect: func(*http.Request, []*http.Request) error {
		return http.ErrUseLastResponse
	}}
	jsonTransport := transport.Clone()
	jsonTransport.ResponseHeaderTimeout = 0
	jsonClient := &http.Client{Transport: jsonTransport, CheckRedirect: client.CheckRedirect}
	return &Service{pool: pool, ttft: ttft, client: client, jsonClient: jsonClient}
}

func (s *Service) open(ctx context.Context, upstream config.Upstream, payload []byte) (*attempt, *Failure) {
	attemptCtx, cancel := context.WithCancel(ctx)
	timer := time.AfterFunc(s.ttft, cancel)
	defer timer.Stop()
	response, failure := s.request(attemptCtx, upstream, payload, true)
	if failure != nil {
		cancel()
		return nil, failure
	}
	a := &attempt{response: response, reader: newEventReader(response.Body), cancel: cancel}
	var err error
	a.prefix, err = firstContent(a.reader)
	timer.Stop()
	if err != nil || attemptCtx.Err() != nil {
		a.close()
		return nil, &Failure{Status: 503, Retry: true, Cause: fmt.Errorf("first content unavailable: %v; context: %v", err, attemptCtx.Err())}
	}
	return a, nil
}

func (s *Service) request(ctx context.Context, upstream config.Upstream, payload []byte, stream bool) (*http.Response, *Failure) {
	url := completionURL(upstream.URL)
	request, err := http.NewRequestWithContext(ctx, http.MethodPost, url, bytes.NewReader(payload))
	if err != nil {
		return nil, &Failure{Status: 502, Cause: err}
	}
	request.Header.Set("Content-Type", "application/json")
	request.Header.Set("Accept", "application/json")
	client := s.jsonClient
	if stream {
		client = s.client
		request.Header.Set("Accept", "text/event-stream")
	}
	if upstream.APIKey != "" {
		request.Header.Set("Authorization", "Bearer "+upstream.APIKey)
	}
	response, err := client.Do(request)
	if err != nil {
		return nil, &Failure{Status: 503, Retry: true, Cause: err}
	}
	if failure := checkResponse(response, stream); failure != nil {
		response.Body.Close()
		return nil, failure
	}
	return response, nil
}

func checkResponse(response *http.Response, stream bool) *Failure {
	status := response.StatusCode
	if status == 429 || status >= 500 {
		return &Failure{Status: status, Retry: true, Cause: fmt.Errorf("upstream HTTP %d", status)}
	}
	if status != http.StatusOK {
		mapped := http.StatusBadGateway
		if status == 400 || status == 422 {
			mapped = status
		}
		return &Failure{Status: mapped, Cause: fmt.Errorf("upstream HTTP %d", status)}
	}
	contentType, _, err := mime.ParseMediaType(response.Header.Get("Content-Type"))
	expected := "application/json"
	if stream {
		expected = "text/event-stream"
	}
	if err != nil || contentType != expected {
		return &Failure{Status: 502, Retry: true, Cause: errors.New("unexpected upstream response content type")}
	}
	return nil
}

func completionURL(base string) string {
	base = strings.TrimRight(base, "/")
	if strings.HasSuffix(base, "/v1") {
		return base + "/chat/completions"
	}
	return base + "/v1/chat/completions"
}

func firstContent(reader *EventReader) ([]bufferedEvent, error) {
	events := make([]bufferedEvent, 0, 4)
	buffered := 0
	for {
		event, err := reader.Next()
		if err != nil {
			return nil, err
		}
		buffered += len(event.Raw)
		if buffered > maxEventBytes {
			return nil, errors.New("upstream pre-content data exceeds limit")
		}
		details, err := inspect(event)
		if err != nil {
			return nil, err
		}
		events = append(events, bufferedEvent{event: event, details: details})
		if details.Meaningful {
			return events, nil
		}
	}
}

func (a *attempt) close() {
	a.cancel()
	a.response.Body.Close()
}
