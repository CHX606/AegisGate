package proxy

import (
	"context"
	"errors"
	"io"
	"log/slog"
	"net/http"
	"strconv"
	"time"

	"aegisgate/gateway/internal/catalog"
)

type Result struct {
	Started       bool
	Fallback      bool
	Node          string
	UpstreamModel string
	Status        int
	TTFTMs        int64
	Usage         Usage
	Error         error
}

func (s *Service) Forward(ctx context.Context, writer http.ResponseWriter, request Request, model catalog.Model) Result {
	started := time.Now()
	attempted, allowed := make(map[string]bool), make(map[string]bool)
	for name := range model.Routes {
		allowed[name] = true
	}
	last := Result{Status: 503, Node: "none", UpstreamModel: "unknown", Error: errors.New("no healthy upstream available")}
	for ctx.Err() == nil {
		upstream, available := s.pool.Next(attempted, allowed)
		if !available {
			break
		}
		attempted[upstream.Name] = true
		route := model.Routes[upstream.Name]
		result, retry := s.forwardAttempt(ctx, writer, request, model.Alias, route, len(attempted) > 1, started)
		s.pool.Record(upstream.Name, retry && ctx.Err() == nil, result.Status)
		if !retry || result.Started {
			return result
		}
		slog.Warn("upstream rejected before output", "node", upstream.Name, "status", result.Status)
		last = result
	}
	if ctx.Err() != nil {
		last.Error, last.Status = ctx.Err(), 504
		if errors.Is(ctx.Err(), context.Canceled) {
			last.Status = 499
		}
	}
	last.Fallback = len(attempted) > 1
	return last
}

func (s *Service) forwardAttempt(ctx context.Context, writer http.ResponseWriter, request Request,
	alias string, route catalog.Route, fallback bool, started time.Time) (Result, bool) {
	result := Result{Node: route.Channel.Name, UpstreamModel: route.Model, Status: 200, Fallback: fallback}
	payload, err := rewriteModel(request.Payload, route.Model)
	if err != nil {
		result.Error, result.Status = err, 400
		return result, false
	}
	if !request.Stream {
		return s.complete(ctx, writer, route, alias, payload, result, started)
	}
	stream, failure := s.open(ctx, route.Channel, payload)
	if failure != nil {
		result.Error, result.Status = failure, failure.Status
		return result, failure.Retry
	}
	defer stream.close()
	result.TTFTMs = time.Since(started).Milliseconds()
	result.Error = transfer(writer, stream, alias, &result)
	return result, result.Error != nil
}

func responseHeaders(writer http.ResponseWriter, result Result) {
	writer.Header().Set("X-Upstream-Node", result.Node)
	writer.Header().Set("X-Fallback-Triggered", strconv.FormatBool(result.Fallback))
	writer.Header().Set("X-TTFT-Ms", strconv.FormatInt(result.TTFTMs, 10))
}

func transfer(writer http.ResponseWriter, stream *attempt, alias string, result *Result) error {
	writer.Header().Set("Content-Type", "text/event-stream")
	writer.Header().Set("Cache-Control", "no-cache")
	writer.Header().Set("X-Accel-Buffering", "no")
	responseHeaders(writer, *result)
	result.Started = true
	writer.WriteHeader(http.StatusOK)
	for _, item := range stream.prefix {
		done, err := writeEvent(writer, item.event, item.details, alias, result)
		if done || err != nil {
			return err
		}
	}
	for {
		event, err := stream.reader.Next()
		if err != nil {
			return err
		}
		done, err := sendEvent(writer, event, alias, result)
		if done || err != nil {
			return err
		}
	}
}

func sendEvent(writer http.ResponseWriter, event Event, alias string, result *Result) (bool, error) {
	details, err := inspect(event)
	if err != nil {
		result.Usage.Valid = false
		return false, err
	}
	return writeEvent(writer, event, details, alias, result)
}

func writeEvent(writer http.ResponseWriter, event Event, details Details, alias string, result *Result) (bool, error) {
	if details.Usage != nil {
		result.Usage = *details.Usage
	}
	var err error
	event, err = aliasEvent(event, alias)
	if err != nil {
		return false, err
	}
	written, err := writer.Write(event.Raw)
	if err != nil {
		return false, err
	}
	if written != len(event.Raw) {
		return false, io.ErrShortWrite
	}
	if err := http.NewResponseController(writer).Flush(); err != nil {
		return false, err
	}
	return details.Done, nil
}
