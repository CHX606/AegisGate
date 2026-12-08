"""Thread-safe fault controls for the local upstream simulator."""

from dataclasses import asdict, dataclass, replace
from threading import Lock


@dataclass(frozen=True)
class Fault:
    status: int = 200
    firstByteDelayMs: int = 0
    chunkDelayMs: int = 0
    disconnectAfterChunks: int | None = None


def validate_fault(payload: dict) -> Fault:
    fields = set(Fault.__dataclass_fields__)
    if set(payload) - fields:
        raise ValueError("unknown fault field")
    fault = Fault(**payload)
    if type(fault.status) is not int or fault.status not in (200, 429, 502, 503):
        raise ValueError("status must be 200, 429, 502, or 503")
    validate_integer(fault.firstByteDelayMs, "firstByteDelayMs", 0, 30000)
    validate_integer(fault.chunkDelayMs, "chunkDelayMs", 0, 5000)
    if fault.disconnectAfterChunks is not None:
        validate_integer(fault.disconnectAfterChunks, "disconnectAfterChunks", 0, 4096)
    return fault


def validate_integer(value: object, name: str, minimum: int, maximum: int) -> int:
    if type(value) is not int or not minimum <= value <= maximum:
        raise ValueError(f"{name} must be an integer between {minimum} and {maximum}")
    return value


class State:
    def __init__(self) -> None:
        self.lock = Lock()
        self.fault = Fault()
        self.requests = 0
        self.completed = 0
        self.disconnected = 0
        self.rejected = 0

    def begin(self) -> Fault:
        with self.lock:
            self.requests += 1
            return replace(self.fault)

    def count(self, name: str) -> None:
        with self.lock:
            setattr(self, name, getattr(self, name) + 1)

    def configure(self, payload: dict) -> dict:
        fault = validate_fault(payload)
        with self.lock:
            self.fault = fault
        return asdict(fault)

    def reset(self) -> dict:
        with self.lock:
            self.fault = Fault()
            self.requests = self.completed = self.disconnected = self.rejected = 0
        return self.snapshot()

    def snapshot(self) -> dict:
        with self.lock:
            return {
                "requests": self.requests,
                "completed": self.completed,
                "disconnected": self.disconnected,
                "rejected": self.rejected,
                "fault": asdict(self.fault),
            }
