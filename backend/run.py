"""Launch the System Health Monitor API."""

from __future__ import annotations

import os

import uvicorn


if __name__ == "__main__":
    # Desktop launcher keeps the API on this PC only.
    # PulseDesk-Phone.bat sets PULSEDESK_HOST=0.0.0.0 so the Android app can connect.
    host = os.environ.get("PULSEDESK_HOST", "127.0.0.1")
    port = int(os.environ.get("PULSEDESK_PORT", "8000"))
    # reload=False keeps live WebSocket streams stable during normal use
    uvicorn.run("app.main:app", host=host, port=port, reload=False)
