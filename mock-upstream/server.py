"""Bounded, local-only fault injection through the Compose loopback ports."""

import hmac
import json
import logging
import os
import socket
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from protocol import completion_chunks, completion_response, parse_completion
from state import State


STATE = State()
ADMIN_TOKEN = os.environ.get("ADMIN_TOKEN", "aegis-local-example-admin")
MAX_BODY = 1024 * 1024


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version = "AegisGateMock/1.0"

    def setup(self) -> None:
        super().setup()
        self.connection.settimeout(35)

    def do_GET(self) -> None:
        if self.path == "/healthz":
            self.reply(200, {"status": "ok"})
        elif self.path == "/v1/models":
            self.reply(200, {"object": "list", "data": [{
                "id": "mock-model", "object": "model", "owned_by": "aegisgate-mock",
            }]})
        elif self.path == "/admin/stats" and self.authorized():
            self.reply(200, STATE.snapshot())
        elif self.path != "/admin/stats":
            self.reply(404, {"error": "not found"})

    def do_POST(self) -> None:
        try:
            self.route_post()
        except (ValueError, json.JSONDecodeError) as error:
            self.reply(400, {"error": str(error)})
        except (BrokenPipeError, ConnectionResetError, socket.timeout):
            STATE.count("disconnected")
            self.close_connection = True

    def route_post(self) -> None:
        if self.path.startswith("/admin/"):
            self.admin_post()
            return
        if self.path != "/v1/chat/completions":
            self.reply(404, {"error": "not found"})
            return
        request = parse_completion(self.read_json())
        fault = STATE.begin()
        if fault.status != 200:
            STATE.count("rejected")
            self.reply(fault.status, {"error": {"message": "injected upstream failure"}})
            return
        if request["stream"]:
            self.stream(request, fault)
        else:
            self.complete(request, fault)

    def complete(self, request: dict, fault) -> None:
        time.sleep(fault.firstByteDelayMs / 1000)
        if fault.disconnectAfterChunks == 0:
            STATE.count("disconnected")
            self.close_connection = True
            return
        self.reply(200, completion_response(request))
        STATE.count("completed")

    def admin_post(self) -> None:
        if not self.authorized():
            return
        payload = self.read_json()
        if self.path == "/admin/fault":
            self.reply(200, STATE.configure(payload))
        elif self.path == "/admin/reset":
            self.reply(200, STATE.reset())
        else:
            self.reply(404, {"error": "not found"})

    def authorized(self) -> bool:
        supplied = self.headers.get("X-Admin-Token", "")
        if hmac.compare_digest(supplied.encode(), ADMIN_TOKEN.encode()):
            return True
        self.reply(401, {"error": "invalid admin token"})
        return False

    def read_json(self) -> dict:
        if self.headers.get("Transfer-Encoding"):
            raise ValueError("chunked request bodies are not supported")
        length = int(self.headers.get("Content-Length", "0"))
        if not 1 <= length <= MAX_BODY:
            raise ValueError("JSON body size must be between 1 byte and 1 MiB")
        payload = json.loads(self.rfile.read(length))
        if not isinstance(payload, dict):
            raise ValueError("JSON body must be an object")
        return payload

    def reply(self, status: int, payload: dict) -> None:
        data = json.dumps(payload, separators=(",", ":")).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Connection", "close")
        self.end_headers()
        self.wfile.write(data)
        self.close_connection = True

    def stream(self, request: dict, fault) -> None:
        self.send_response(200)
        self.send_header("Content-Type", "text/event-stream")
        self.send_header("Cache-Control", "no-cache")
        self.send_header("Connection", "close")
        self.end_headers()
        self.wfile.flush()
        self.close_connection = True
        time.sleep(fault.firstByteDelayMs / 1000)
        for index, chunk in enumerate(completion_chunks(request)):
            if fault.disconnectAfterChunks is not None and index >= fault.disconnectAfterChunks:
                STATE.count("disconnected")
                return
            self.wfile.write(chunk)
            self.wfile.flush()
            time.sleep(fault.chunkDelayMs / 1000)
        STATE.count("completed")

    def log_message(self, format: str, *args) -> None:
        logging.info("%s %s", self.client_address[0], format % args)


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(message)s")
    logging.info("mock upstream listening on :8090")
    ThreadingHTTPServer(("0.0.0.0", 8090), Handler).serve_forever()
