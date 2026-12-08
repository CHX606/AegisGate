package proxy

import (
	"net/http/httptest"
	"strings"
	"testing"
)

func TestParseSupportsStreamingAndJSONWithBoundedBody(t *testing.T) {
	for _, stream := range []string{"true", "false"} {
		body := `{"model":"alias","messages":[{"role":"user","content":"hello"}],"stream":` + stream + `,"max_tokens":16}`
		request := httptest.NewRequest("POST", "/v1/chat/completions", strings.NewReader(body))
		request.Header.Set("Content-Type", "application/json")
		parsed, err := Parse(httptest.NewRecorder(), request)
		if err != nil {
			t.Fatal(err)
		}
		if parsed.Reserve != int64(len(body)+16+64) {
			t.Fatal("reservation estimate changed")
		}
		if strings.Contains(string(parsed.Payload), "include_usage") != (stream == "true") {
			t.Fatal("stream options incorrect")
		}
	}
}

func TestMalformedUsageDoesNotSilentlyBecomeZeroCost(t *testing.T) {
	for _, data := range []string{`{"prompt_tokens":1}`, `{"prompt_tokens":1,"completion_tokens":2,"total_tokens":0}`, `{"prompt_tokens":-1,"completion_tokens":2,"total_tokens":1}`} {
		if _, err := parseUsage([]byte(data)); err == nil {
			t.Fatalf("accepted usage %s", data)
		}
	}
}
