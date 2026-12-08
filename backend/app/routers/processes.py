from __future__ import annotations

from fastapi import APIRouter, Query

from app.models import ActionResult, KillProcessRequest
from app.services.collector import collector

router = APIRouter(prefix="/api/processes", tags=["processes"])


@router.get("")
def list_processes(
    limit: int = Query(default=40, ge=1, le=200),
    sort_by: str = Query(default="cpu", pattern="^(cpu|memory|name|pid)$"),
):
    return collector.list_processes(limit=limit, sort_by=sort_by)


@router.post("/kill", response_model=ActionResult)
def kill_process(body: KillProcessRequest):
    ok, message = collector.kill_process(body.pid, force=body.force)
    return ActionResult(success=ok, message=message, details={"pid": body.pid, "force": body.force})
