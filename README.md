# PulseDesk — System Health Monitor

Interactive, live system-health dashboard built with **React** and **Python (FastAPI)**.

Monitor CPU, memory, storage, network, and processes; get a health score; and receive actionable fix recommendations — all in one place.

---

## Documentation

**Full documentation lives in [`docs/`](docs/README.md).**

| Guide | Link |
|-------|------|
| Docs home | [docs/README.md](docs/README.md) |
| Getting started | [docs/getting-started.md](docs/getting-started.md) |
| Architecture & diagrams | [docs/architecture.md](docs/architecture.md) |
| User guide | [docs/user-guide.md](docs/user-guide.md) |
| API reference | [docs/api-reference.md](docs/api-reference.md) |
| Backend | [docs/backend.md](docs/backend.md) |
| Frontend | [docs/frontend.md](docs/frontend.md) |
| Deployment | [docs/deployment.md](docs/deployment.md) |
| Security & operations | [docs/security-and-operations.md](docs/security-and-operations.md) |
| Troubleshooting | [docs/troubleshooting.md](docs/troubleshooting.md) |

---

## Quick start (Windows)

### One-click

Double-click **`PulseDesk.bat`** (or the Desktop **PulseDesk** shortcut).

Opens http://127.0.0.1:8000

### Development

```powershell
# Terminal 1
cd backend
python -m pip install -r requirements.txt
python run.py

# Terminal 2
cd frontend
npm install
npm run dev
```

UI: http://127.0.0.1:5173 · API docs: http://127.0.0.1:8000/docs

---

## Stack

- **Backend:** Python, FastAPI, psutil, WebSockets, Uvicorn  
- **Frontend:** React, TypeScript, Vite, Recharts, Lucide  

## Features

- Live metrics via WebSocket (REST polling fallback)
- CPU overall + per-core charts
- RAM / swap pressure and trends
- Disk capacity + I/O throughput
- Network rates, totals, interfaces
- Process explorer with end/kill
- Health score + prioritized fix suggestions
- System identity, uptime, battery
- Windows double-click launcher

## Architecture (summary)

```mermaid
flowchart LR
  OS[Host OS] --> PS[psutil]
  PS --> API[FastAPI :8000]
  API <--> UI[React Dashboard]
  API -->|WS live| UI
```

See [docs/architecture.md](docs/architecture.md) for full design diagrams.

## License / usage

Local operator tool for personal or trusted-environment monitoring. Review [security guidance](docs/security-and-operations.md) before exposing beyond localhost.

**Version:** 1.0.0
