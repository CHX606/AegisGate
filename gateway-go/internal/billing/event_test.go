package billing

import "testing"

func TestPriceUsesIndependentInputOutputRatesAndSixDecimals(t *testing.T) {
	cases := []struct {
		input, output      string
		prompt, completion int64
		want               string
	}{
		{"1", "2", 5, 16, "0.000037"},
		{"1.250000", "5.500000", 1000000, 1000000, "6.750000"},
		{"0.1", "0.2", 1, 2, "0.000001"},
		{"0", "0", 100, 200, "0.000000"},
	}
	for _, c := range cases {
		event := Event{InputPrice: c.input, OutputPrice: c.output, PromptTokens: c.prompt, CompletionTokens: c.completion}
		if err := event.Price(); err != nil {
			t.Fatal(err)
		}
		if event.CostAmount != c.want || event.Currency != "USD" {
			t.Fatalf("got %+v want %s", event, c.want)
		}
	}
}

func TestPriceRejectsMalformedNegativeOrOverflowingAmounts(t *testing.T) {
	for _, event := range []Event{
		{InputPrice: "invalid", OutputPrice: "1"}, {InputPrice: "-1", OutputPrice: "1"},
		{InputPrice: "1", OutputPrice: "1", PromptTokens: -1},
		{InputPrice: "999999999999", OutputPrice: "1", PromptTokens: 2000000},
	} {
		if event.Price() == nil {
			t.Fatalf("accepted invalid amount: %+v", event)
		}
	}
}
