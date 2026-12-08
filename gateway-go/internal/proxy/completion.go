package proxy

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"time"

	"aegisgate/gateway/internal/catalog"
)

const maxResponseBytes = 4 * 1024 * 1024

func (s *Service) complete(ctx context.Context, writer http.ResponseWriter, route catalog.Route,
	alias string, payload []byte, result Result, started time.Time) (Result, bool) {
	response, failure := s.request(ctx, route.Channel, payload, false)
	if failure != nil {
		result.Status, result.Error = failure.Status, failure
		return result, failure.Retry
	}
	defer response.Body.Close()
	result.TTFTMs = time.Since(started).Milliseconds()
	data, err := io.ReadAll(io.LimitReader(response.Body, maxResponseBytes+1))
	if err != nil || len(data) > maxResponseBytes {
		result.Status, result.Error = 502, errors.New("upstream JSON response unreadable or too large")
		return result, true
	}
	result.Usage, err = completionUsage(data)
	if err != nil {
		result.Status, result.Error = 502, err
		return result, true
	}
	data, err = rewriteModel(data, alias)
	if err != nil {
		result.Status, result.Error = 502, err
		return result, true
	}
	responseHeaders(writer, result)
	writer.Header().Set("Content-Type", "application/json")
	result.Started = true
	writer.WriteHeader(200)
	_, result.Error = writer.Write(data)
	return result, false
}

func completionUsage(data []byte) (Usage, error) {
	var body struct {
		Usage   json.RawMessage   `json:"usage"`
		Choices []json.RawMessage `json:"choices"`
		Error   json.RawMessage   `json:"error"`
	}
	if err := json.Unmarshal(data, &body); err != nil {
		return Usage{}, errors.New("invalid upstream JSON")
	}
	if len(body.Choices) == 0 || (len(body.Error) > 0 && string(body.Error) != "null") {
		return Usage{}, errors.New("upstream JSON has no completion")
	}
	usage, err := parseUsage(body.Usage)
	if err != nil || usage == nil {
		return Usage{}, err
	}
	return *usage, nil
}
