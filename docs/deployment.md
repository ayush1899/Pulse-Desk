# Deployment & Packaging

PulseDesk is primarily a **local workstation application**. This document covers packaging for everyday use and optional hardened hosting.

## 1. Modes comparison

| Mode | Processes | URL | Best for |
|------|-----------|-----|----------|
| Dev | Uvicorn + Vite | `:5173` (proxy to `:8000`) | UI development |
| Single-server | Uvicorn only | `:8000` | Daily use / demos |
| Launcher | Background Uvicorn | Opens `:8000` | Non-technical users |

## 2. Production build steps

```powershell
cd frontend
npm ci   # or npm install
npm run build

cd ..\backend
python -m pip install -r requirements.txt
python -m uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Confirm `frontend/dist/index.html` exists. FastAPI serves it automatically when present.

## 3. Windows launcher packaging

Files:

| Artifact | Role |
|----------|------|
| `PulseDesk.bat` | Visible console launcher |
| `PulseDesk.vbs` | Starts PowerShell launcher with less UI chrome |
| `Launch-PulseDesk.ps1` | Build-if-needed, start API, open browser |
| Desktop `PulseDesk.lnk` | Shortcut to the `.bat` |

Distribute the whole project folder (or a zip of it). Users need Python (and Node only for first UI build if `dist/` is not prebundled).

**Recommended release zip contents**

- Include prebuilt `frontend/dist/` so end users need **Python only**.
- Include `backend/`, launchers, `docs/`, `README.md`.
- Exclude `frontend/node_modules/`, `__pycache__/`, `.git/`.

## 4. Binding & network exposure

Default bind: `127.0.0.1` (localhost only).

`PulseDesk.apk` is an on-device dashboard. It shows the phone’s own CPU, memory, storage, network, battery, and recent apps. Grant **Usage access** when the app asks so the app list and Stop action can work. It does not need the PC server.

Play Console upload uses `PulseDesk.aab` version 1.4.0, signed with the upload key in `android/pulsedesk-upload.jks` (kept off git). The listing publisher is Jarvis Web Technologies. Founder: Ayush Ranjan Srivastava. Uninstall any older sideloaded PulseDesk first, because this release uses a new signing key. Target API is 36. The privacy policy is [docs/privacy-policy.md](privacy-policy.md). Publishing steps are in [docs/play-store.md](play-store.md).

`PulseDesk-Phone.bat` is separate: it publishes the PC dashboard on the local network for a phone browser. See [Security & Operations](security-and-operations.md).

## 5. Process management (optional)

### Run as a background job (PowerShell)

```powershell
Start-Process python -ArgumentList "run.py" -WorkingDirectory "C:\Users\DELL\Desktop\Projects\Health Check\backend" -WindowStyle Hidden
```

### Stop

```powershell
Get-NetTCPConnection -LocalPort 8000 | Select-Object -ExpandProperty OwningProcess -Unique | ForEach-Object { Stop-Process -Id $_ -Force }
```

## 6. Environment matrix

| Variable / setting | Location | Notes |
|--------------------|----------|-------|
| Host/port | `backend/run.py` | Change carefully; update launcher |
| History length | `MetricsHistory(maxlen=...)` | Chart depth |
| WS interval | `metrics.py` sleep `1.5` | Live cadence |
| Vite port | `vite.config.ts` | Dev only |

No `.env` is required for v1.0.0.

## 7. CI suggestions (future)

1. `pip install -r backend/requirements.txt`
2. Import smoke: `python -c "from app.main import app"`
3. `npm ci && npm run build` in `frontend/`
4. Optional: Playwright smoke against built SPA + API

Next: [Security & Operations](security-and-operations.md)
