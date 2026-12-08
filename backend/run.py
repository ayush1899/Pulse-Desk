"""Launch the System Health Monitor API."""

from __future__ import annotations

import uvicorn


if __name__ == "__main__":
    # reload=False keeps live WebSocket streams stable during normal use
    uvicorn.run("app.main:app", host="127.0.0.1", port=8000, reload=False)
