# Backend Guide

## Stack

| Package | Role |
|---------|------|
| FastAPI | HTTP + WebSocket application |
| Uvicorn | ASGI server |
| psutil | Host metrics / process control |
| Pydantic v2 | Request/response models |
| websockets | WS transport (via Uvicorn) |

Install:

```powershell
cd backend
python -m pip install -r requirements.txt
```

## Entry points

| File | Purpose |
|------|---------|
| `run.py` | `uvicorn.run("app.main:app", host=127.0.0.1, port=8000, reload=False)` |
| `app/main.py` | App instance, CORS, routers, optional SPA static hosting |

`reload=False` by default keeps live WebSocket sessions stable.

## Module map

### `models.py`

Canonical API schemas: `Snapshot`, `HistoryPoint`, `ProcessInfo`, `HealthInsight`, `KillProcessRequest`, `ActionResult`, etc.

### `services/collector.py` — `MetricsCollector`

Responsibilities:

- Prime CPU percent counters at startup
- Build snapshots (CPU, memory, disks, disk IO rates, network rates, interfaces, battery)
- Maintain short-lived caches (snapshot, disks, interfaces, process sample)
- List processes with CPU priming for the Processes API
- Terminate/kill processes safely with wait/escalate

Singleton: `collector`

### `services/history.py` — `MetricsHistory`

Thread-safe `deque` (default maxlen 180) of `HistoryPoint`.

Singleton: `history`

### `services/insights.py`

- `compute_health_score(...)` → `(score, insights)`
- `network_insights(network)` → optional NIC warnings

### Routers

| Router | Prefix | Endpoints |
|--------|--------|-----------|
| `metrics` | `/api` | snapshot, history, system, ws/live |
| `processes` | `/api/processes` | list, kill |

## Running

```powershell
cd backend
python run.py
# or
python -m uvicorn app.main:app --host 127.0.0.1 --port 8000
```

## Testing collectors manually

```powershell
cd backend
python -c "from app.services.collector import collector; s=collector.collect_snapshot(); print(s.health_score, s.cpu.percent, len(s.insights))"
```

## Extending metrics

1. Add fields to Pydantic models in `models.py`.
2. Populate them in `MetricsCollector`.
3. Mirror types in `frontend/src/api/types.ts`.
4. Render in a panel or chart.
5. Optionally add insight rules in `insights.py`.

## Performance notes

- Avoid calling `list_processes` from the hot WebSocket path (use `_top_processes_fast` + cache).
- Prefer attribute subsets in `process_iter([...])`.
- Keep WS interval ≥ 1s on constrained hardware.

Next: [Frontend Guide](frontend.md) · [API Reference](api-reference.md)
