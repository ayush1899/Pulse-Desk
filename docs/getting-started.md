# Getting Started

This guide takes you from a clean machine to a running PulseDesk dashboard.

## 1. Prerequisites

| Dependency | Minimum | Purpose |
|------------|---------|---------|
| **Python** | 3.10+ (3.11+ recommended) | Backend API & metrics |
| **Node.js** | 18+ LTS (20+ recommended) | Frontend build / dev server |
| **npm** | Ships with Node | Frontend packages |
| **OS** | Windows 10/11 (tested) | Host metrics via psutil |
| **Browser** | Chromium / Edge / Firefox / Chrome | Dashboard UI |

Optional:

- Administrator privileges — required only to end protected/system processes
- PowerShell 5+ — used by Windows launcher scripts

Verify:

```powershell
python --version
node --version
npm --version
```

## 2. Project layout (high level)

```text
Health Check/
├── backend/                 # FastAPI application
│   ├── app/
│   │   ├── main.py
│   │   ├── models.py
│   │   ├── routers/
│   │   └── services/
│   ├── requirements.txt
│   └── run.py
├── frontend/                # React + Vite application
│   ├── src/
│   ├── package.json
│   └── dist/                # Production build (after npm run build)
├── docs/                    # This documentation
├── PulseDesk.bat            # Double-click launcher
├── PulseDesk.vbs
├── Launch-PulseDesk.ps1
├── start-backend.ps1
├── start-frontend.ps1
└── README.md
```

## 3. Installation

### Backend

```powershell
cd "C:\Users\DELL\Desktop\Projects\Health Check\backend"
python -m pip install -r requirements.txt
```

Key packages: `fastapi`, `uvicorn[standard]`, `psutil`, `pydantic`, `websockets`.

### Frontend

```powershell
cd "C:\Users\DELL\Desktop\Projects\Health Check\frontend"
npm install
```

## 4. Ways to run

### Option A — One-click launcher (recommended for daily use)

1. Double-click **`PulseDesk.bat`** in the project root  
   *or* the **PulseDesk** shortcut on the Desktop  
   *or* `PulseDesk.vbs` (quieter window)
2. The launcher will:
   - Build `frontend/dist` on first run if missing
   - Start the Python API on port **8000** if it is not already healthy
   - Open **http://127.0.0.1:8000** in your default browser

Launcher script: `Launch-PulseDesk.ps1`

### Option B — Development mode (hot reload UI)

Terminal 1 — API:

```powershell
cd backend
python run.py
```

Terminal 2 — Vite:

```powershell
cd frontend
npm run dev
```

Open **http://127.0.0.1:5173**

Vite proxies `/api` (HTTP + WebSocket) to `http://127.0.0.1:8000` (see `frontend/vite.config.ts`).

Helpers:

```powershell
.\start-backend.ps1
.\start-frontend.ps1
```

### Option C — Production-style single process

```powershell
cd frontend
npm run build
cd ..\backend
python -m uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Open **http://127.0.0.1:8000**

FastAPI serves the SPA from `frontend/dist` and exposes the API under `/api/*`.

## 5. Verify it works

| Check | Expected |
|-------|----------|
| `GET http://127.0.0.1:8000/api/health` | `{"status":"ok","service":"system-health-monitor"}` |
| `GET http://127.0.0.1:8000/api/snapshot` | JSON with `cpu`, `memory`, `health_score`, `insights` |
| `http://127.0.0.1:8000/docs` | Interactive OpenAPI (Swagger UI) |
| Dashboard sidebar | Live pill shows **Live stream** |
| Overview tiles | CPU / Memory / Disk / Network updating |

Interactive API docs: [http://127.0.0.1:8000/docs](http://127.0.0.1:8000/docs)

## 6. Default ports

| Service | Port | Notes |
|---------|------|--------|
| FastAPI / Uvicorn | `8000` | API + production UI |
| Vite dev server | `5173` | Dev UI only |

If port 8000 is busy, stop the conflicting process or change the port in `backend/run.py` and the launcher URL.

## 7. First-run expectations

- First snapshot may take 1–3 seconds while process tables and disk mounts are scanned.
- Subsequent live samples are faster due to caching (snapshot ~0.9s reuse window; disk/process/interface caches).
- Ending some Windows processes may fail with **Access denied** unless the backend runs as Administrator.

## 8. Stopping the app

- Close the browser tab anytime (backend can keep running).
- Stop the Python process in its terminal with `Ctrl+C`, or end `python` hosting `run.py` from Task Manager.
- Stop Vite with `Ctrl+C` in the frontend terminal.

Next: [Architecture](architecture.md) · [User Guide](user-guide.md)
