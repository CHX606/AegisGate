package proxy

import (
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"mime"
	"net/http"
)

const maxBodyBytes = 128 * 1024

type Message struct {
	Role    string `json:"role"`
	Content string `json:"content"`
}

type Request struct {
	Model     string    `json:"model"`
	Messages  []Message `json:"messages"`
	Stream    bool      `json:"stream"`
	MaxTokens int64     `json:"max_tokens"`
	Payload   []byte    `json:"-"`
	Reserve   int64     `json:"-"`
}

func Parse(w http.ResponseWriter, r *http.Request) (Request, error) {
	var request Request
	contentType, _, typeErr := mime.ParseMediaType(r.Header.Get("Content-Type"))
	if typeErr != nil || contentType != "application/json" {
		return request, errors.New("Content-Type must be application/json")
	}
	body, err := io.ReadAll(http.MaxBytesReader(w, r.Body, maxBodyBytes))
	if err != nil {
		return request, fmt.Errorf("request body must be at most %d bytes", maxBodyBytes)
	}
	if err := json.Unmarshal(body, &request); err != nil {
		return request, errors.New("invalid JSON chat request; messages must contain text")
	}
	if err := request.validate(); err != nil {
		return request, err
	}
	request.Payload, err = includeUsage(body, request.Stream)
	request.Reserve = int64(len(body)) + request.MaxTokens + 64
	return request, err
}

func (r Request) validate() error {
	if r.MaxTokens < 1 || r.MaxTokens > 4096 {
		return errors.New("max_tokens must be in 1..4096")
	}
	if r.Model == "" || len(r.Model) > 128 || len(r.Messages) == 0 || len(r.Messages) > 64 {
		return errors.New("provide a model (1..128 bytes) and 1..64 messages")
	}
	for _, message := range r.Messages {
		if message.Role != "system" && message.Role != "user" && message.Role != "assistant" && message.Role != "developer" {
			return errors.New("supported roles are system, user, assistant and developer")
		}
		if len(message.Content) > 32768 {
			return errors.New("message text must be at most 32768 bytes")
		}
	}
	return nil
}

func includeUsage(body []byte, stream bool) ([]byte, error) {
	var fields map[string]json.RawMessage
	if err := json.Unmarshal(body, &fields); err != nil {
		return nil, err
	}
	allowed := map[string]bool{"model": true, "messages": true, "stream": true,
		"max_tokens": true, "temperature": true, "top_p": true, "seed": true,
		"frequency_penalty": true, "presence_penalty": true, "stop": true, "stream_options": true}
	for key := range fields {
		if !allowed[key] {
			return nil, fmt.Errorf("unsupported request field %q", key)
		}
	}
	if !stream {
		delete(fields, "stream_options")
		return json.Marshal(fields)
	}
	options := map[string]json.RawMessage{}
	if value, exists := fields["stream_options"]; exists {
		if err := json.Unmarshal(value, &options); err != nil || options == nil {
			return nil, errors.New("stream_options must be an object")
		}
	}
	options["include_usage"] = json.RawMessage("true")
	encoded, err := json.Marshal(options)
	if err != nil {
		return nil, err
	}
	fields["stream_options"] = encoded
	return json.Marshal(fields)
}
