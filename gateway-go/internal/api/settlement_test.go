package api

import (
	"errors"
	"testing"
	"time"

	"aegisgate/gateway/internal/billing"
	"aegisgate/gateway/internal/proxy"
)

func TestOutcomeNeverBillsUnstartedFailure(t *testing.T) {
	reserved := billing.Event{PromptTokens: 1000, CompletionTokens: 100, InputPrice: "1", OutputPrice: "2"}
	result := proxy.Result{Status: 503, Error: errors.New("upstream unavailable")}
	event := outcome(reserved, result, time.Now(), nil)
	if err := event.Price(); err != nil {
		t.Fatal(err)
	}
	if event.CostAmount != "0.000000" || event.ConsumeTokens != 0 || event.Status != "FAILED" {
		t.Fatalf("failed call charged: %+v", event)
	}
}

func TestOutcomeBillsPartialStreamUsingActualReportedUsage(t *testing.T) {
	reserved := billing.Event{PromptTokens: 1000, CompletionTokens: 100, InputPrice: "1", OutputPrice: "2"}
	result := proxy.Result{Started: true, Status: 200, Usage: proxy.Usage{Valid: true, Prompt: 5, Completion: 6}, Error: errors.New("client gone")}
	event := outcome(reserved, result, time.Now(), errors.New("cancelled"))
	if err := event.Price(); err != nil {
		t.Fatal(err)
	}
	if event.CostAmount != "0.000017" || event.Status != "CANCELLED" {
		t.Fatalf("actual usage lost: %+v", event)
	}
}

func TestOutcomeRetainsReservationSplitWhenUsageMissing(t *testing.T) {
	reserved := billing.Event{PromptTokens: 1000, CompletionTokens: 100, InputPrice: "1", OutputPrice: "2"}
	result := proxy.Result{Started: true, Status: 200, Error: errors.New("truncated")}
	event := outcome(reserved, result, time.Now(), nil)
	if err := event.Price(); err != nil {
		t.Fatal(err)
	}
	if event.CostAmount != "0.001200" || event.Status != "INCOMPLETE" {
		t.Fatalf("reservation snapshot lost: %+v", event)
	}
}
