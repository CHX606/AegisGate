package billing

import (
	"errors"
	"github.com/shopspring/decimal"
)

type Event struct {
	RequestID         string `json:"requestId"`
	TenantID          int64  `json:"tenantId"`
	ModelName         string `json:"modelName"`
	PromptTokens      int64  `json:"promptTokens"`
	CompletionTokens  int64  `json:"completionTokens"`
	ConsumeTokens     int64  `json:"consumeTokens"`
	CostAmount        string `json:"costAmount"`
	UpstreamNode      string `json:"upstreamNode"`
	FallbackTriggered bool   `json:"fallbackTriggered"`
	UpstreamModel     string `json:"upstreamModel"`
	InputPrice        string `json:"inputPrice"`
	OutputPrice       string `json:"outputPrice"`
	Currency          string `json:"currency"`
	Status            string `json:"status"`
	HTTPStatus        int    `json:"httpStatus"`
	LatencyMs         int64  `json:"latencyMs"`
	TTFTMs            int64  `json:"ttftMs"`
	ErrorCode         string `json:"errorCode"`
}

func (e *Event) Price() error {
	input, err := decimal.NewFromString(e.InputPrice)
	if err != nil || input.IsNegative() {
		return errors.New("invalid input price snapshot")
	}
	output, err := decimal.NewFromString(e.OutputPrice)
	if err != nil || output.IsNegative() {
		return errors.New("invalid output price snapshot")
	}
	if e.PromptTokens < 0 || e.CompletionTokens < 0 {
		return errors.New("negative token usage")
	}
	e.ConsumeTokens = e.PromptTokens + e.CompletionTokens
	cost := input.Mul(decimal.NewFromInt(e.PromptTokens)).Add(output.Mul(decimal.NewFromInt(e.CompletionTokens)))
	cost = cost.Div(decimal.NewFromInt(1000000)).Round(6)
	if cost.GreaterThan(decimal.RequireFromString("999999999999.999999")) {
		return errors.New("usage cost exceeds accounting range")
	}
	e.Currency, e.CostAmount = "USD", cost.StringFixed(6)
	return nil
}
