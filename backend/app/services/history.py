from __future__ import annotations

from collections import deque
from threading import Lock

from app.models import HistoryPoint


class MetricsHistory:
    """Ring buffer of recent metric samples for charting."""

    def __init__(self, maxlen: int = 180) -> None:
        self._points: deque[HistoryPoint] = deque(maxlen=maxlen)
        self._lock = Lock()

    def add(self, point: HistoryPoint) -> None:
        with self._lock:
            self._points.append(point)

    def get(self, limit: int | None = None) -> list[HistoryPoint]:
        with self._lock:
            data = list(self._points)
        if limit is not None and limit > 0:
            return data[-limit:]
        return data

    def clear(self) -> None:
        with self._lock:
            self._points.clear()


history = MetricsHistory(maxlen=180)
