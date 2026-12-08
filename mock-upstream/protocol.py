"""Small OpenAI-compatible SSE fixture; usage units are deterministic, not BPE."""

import json
import time
import uuid

from state import validate_integer


def parse_completion(body: dict) -> dict:
    if not isinstance(body.get("stream", False), bool):
        raise ValueError("stream must be a boolean")
    model = body.get("model", "mock-model")
    if not isinstance(model, str) or not 1 <= len(model) <= 128:
        raise ValueError("model must be a string of 1..128 characters")
    messages = body.get("messages")
    if not isinstance(messages, list) or not 1 <= len(messages) <= 100:
        raise ValueError("messages must be a list containing 1..100 messages")
    prompt_tokens = sum(message_units(message) for message in messages)
    maximum = body.get("max_tokens", body.get("max_completion_tokens", 16))
    tokens = validate_integer(maximum, "max_tokens", 1, 4096)
    return {"model": model, "promptTokens": prompt_tokens, "tokens": tokens,
            "stream": body.get("stream", False)}


def message_units(message: object) -> int:
    if not isinstance(message, dict):
        raise ValueError("each message must be an object")
    if message.get("role") not in ("system", "user", "assistant", "tool", "developer"):
        raise ValueError("invalid message role")
    content = message.get("content")
    if not isinstance(content, str):
        raise ValueError("mock message content must be a string")
    return len(content.encode("utf-8"))


def completion_chunks(request: dict):
    base = {
        "id": f"chatcmpl-{uuid.uuid4()}",
        "object": "chat.completion.chunk",
        "created": int(time.time()),
        "model": request["model"],
    }
    for index in range(request["tokens"]):
        delta = {"content": "AegisGate" if index == 0 else " token"}
        if index == 0:
            delta["role"] = "assistant"
        yield frame(base, [{"index": 0, "delta": delta, "finish_reason": None}])
    yield frame(base, [{"index": 0, "delta": {}, "finish_reason": "stop"}])
    yield frame(base, [], {
        "prompt_tokens": request["promptTokens"],
        "completion_tokens": request["tokens"],
        "total_tokens": request["promptTokens"] + request["tokens"],
    })
    yield b"data: [DONE]\n\n"


def frame(base: dict, choices: list, usage: dict | None = None) -> bytes:
    event = {**base, "choices": choices}
    if usage is not None:
        event["usage"] = usage
    return f"data: {json.dumps(event, separators=(',', ':'))}\n\n".encode()


def completion_response(request: dict) -> dict:
    return {
        "id": f"chatcmpl-{uuid.uuid4()}", "object": "chat.completion",
        "created": int(time.time()), "model": request["model"],
        "choices": [{"index": 0, "finish_reason": "stop", "message": {
            "role": "assistant", "content": "AegisGate" + " token" * (request["tokens"] - 1),
        }}],
        "usage": {"prompt_tokens": request["promptTokens"],
                  "completion_tokens": request["tokens"],
                  "total_tokens": request["promptTokens"] + request["tokens"]},
    }
