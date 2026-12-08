from __future__ import annotations

import asyncio

from fastapi import APIRouter, Query, WebSocket, WebSocketDisconnect

from app.services.collector import collector
from app.services.history import history

router = APIRouter(prefix="/api", tags=["metrics"])


@router.get("/snapshot")
def get_snapshot():
    return collector.collect_snapshot()


@router.get("/history")
def get_history(limit: int = Query(default=120, ge=1, le=500)):
    return history.get(limit)


@router.get("/system")
def get_system():
    return collector.system_info()


@router.websocket("/ws/live")
async def live_metrics(websocket: WebSocket):
    await websocket.accept()
    try:
        while True:
            snapshot = await asyncio.to_thread(collector.collect_snapshot)
            await websocket.send_text(snapshot.model_dump_json())
            await asyncio.sleep(1.5)
    except (WebSocketDisconnect, asyncio.CancelledError):
        return
    except Exception:
        try:
            await websocket.close()
        except Exception:
            pass
