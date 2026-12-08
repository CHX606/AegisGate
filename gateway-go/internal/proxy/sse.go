package proxy

import (
	"bufio"
	"bytes"
	"encoding/json"
	"errors"
	"io"
	"strings"
)

const maxEventBytes = 256 * 1024

type Event struct {
	Raw  []byte
	Data []byte
}

type Usage struct {
	Prompt     int64 `json:"prompt_tokens"`
	Completion int64 `json:"completion_tokens"`
	Total      int64 `json:"total_tokens"`
	Valid      bool  `json:"-"`
}

type Details struct {
	Meaningful bool
	Done       bool
	Usage      *Usage
}

type EventReader struct{ scanner *bufio.Scanner }

func newEventReader(reader io.Reader) *EventReader {
	scanner := bufio.NewScanner(reader)
	scanner.Buffer(make([]byte, 4096), maxEventBytes)
	return &EventReader{scanner: scanner}
}

func (r *EventReader) Next() (Event, error) {
	var event Event
	for r.scanner.Scan() {
		line := r.scanner.Text()
		if len(event.Raw)+len(line)+1 > maxEventBytes {
			return event, errors.New("upstream SSE event exceeds limit")
		}
		event.Raw = append(event.Raw, line...)
		event.Raw = append(event.Raw, '\n')
		if strings.HasPrefix(line, "data:") {
			event.Data = append(event.Data, strings.TrimPrefix(strings.TrimPrefix(line, "data:"), " ")...)
			event.Data = append(event.Data, '\n')
		}
		if line == "" {
			event.Data = bytes.TrimSpace(event.Data)
			return event, nil
		}
	}
	if err := r.scanner.Err(); err != nil {
		return event, err
	}
	return event, io.ErrUnexpectedEOF
}

func inspect(event Event) (Details, error) {
	if len(event.Data) == 0 {
		return Details{}, nil
	}
	if bytes.Equal(event.Data, []byte("[DONE]")) {
		return Details{Done: true, Meaningful: true}, nil
	}
	var chunk struct {
		Usage   json.RawMessage `json:"usage"`
		Error   json.RawMessage `json:"error"`
		Choices []struct {
			Delta struct {
				Content string `json:"content"`
			} `json:"delta"`
			FinishReason *string `json:"finish_reason"`
		} `json:"choices"`
	}
	if err := json.Unmarshal(event.Data, &chunk); err != nil {
		return Details{}, errors.New("upstream returned invalid SSE JSON")
	}
	if len(chunk.Error) > 0 && string(chunk.Error) != "null" {
		return Details{}, errors.New("upstream returned an SSE error")
	}
	usage, err := parseUsage(chunk.Usage)
	if err != nil {
		return Details{}, err
	}
	result := Details{Usage: usage, Meaningful: usage != nil}
	for _, choice := range chunk.Choices {
		result.Meaningful = result.Meaningful || choice.Delta.Content != "" || choice.FinishReason != nil
	}
	return result, nil
}

func (u *Usage) acceptable() bool {
	u.Valid = u.Prompt >= 0 && u.Completion >= 0 && u.Prompt <= 9000000000000 &&
		u.Completion <= 9000000000000 && u.Total == u.Prompt+u.Completion && u.Total <= 9000000000000
	return u.Valid
}

func parseUsage(data json.RawMessage) (*Usage, error) {
	if len(data) == 0 || bytes.Equal(data, []byte("null")) {
		return nil, nil
	}
	var wire struct {
		Prompt     *int64 `json:"prompt_tokens"`
		Completion *int64 `json:"completion_tokens"`
		Total      *int64 `json:"total_tokens"`
	}
	if err := json.Unmarshal(data, &wire); err != nil {
		return nil, errors.New("upstream returned malformed usage")
	}
	if wire.Prompt == nil || wire.Completion == nil || wire.Total == nil {
		return nil, errors.New("upstream usage omitted token counts")
	}
	usage := &Usage{Prompt: *wire.Prompt, Completion: *wire.Completion, Total: *wire.Total}
	if !usage.acceptable() {
		return nil, errors.New("upstream returned invalid usage")
	}
	return usage, nil
}
