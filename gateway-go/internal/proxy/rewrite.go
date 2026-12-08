package proxy

import (
	"bytes"
	"encoding/json"
	"strings"
)

func rewriteModel(payload []byte, model string) ([]byte, error) {
	var fields map[string]json.RawMessage
	if err := json.Unmarshal(payload, &fields); err != nil {
		return nil, err
	}
	encoded, err := json.Marshal(model)
	if err != nil {
		return nil, err
	}
	if bytes.Equal(bytes.TrimSpace(fields["model"]), encoded) {
		return payload, nil
	}
	fields["model"] = encoded
	return json.Marshal(fields)
}

func aliasEvent(event Event, alias string) (Event, error) {
	if len(event.Data) == 0 || bytes.Equal(event.Data, []byte("[DONE]")) {
		return event, nil
	}
	data, err := rewriteModel(event.Data, alias)
	if err != nil {
		return event, err
	}
	var raw strings.Builder
	written := false
	for _, line := range strings.Split(string(event.Raw), "\n") {
		if strings.HasPrefix(line, "data:") {
			if !written {
				raw.WriteString("data: " + string(data) + "\n")
				written = true
			}
			continue
		}
		if line != "" {
			raw.WriteString(line + "\n")
		}
	}
	raw.WriteByte('\n')
	return Event{Raw: []byte(raw.String()), Data: data}, nil
}
