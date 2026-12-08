# Troubleshooting

## Quick diagnostics

```powershell
# API alive?
Invoke-RestMethod http://127.0.0.1:8000/api/health

# Snapshot works?
Invoke-RestMethod http://127.0.0.1:8000/api/snapshot | Select health_score

# Who owns port 8000?
Get-NetTCPConnection -LocalPort 8000 -ErrorAction SilentlyContinue |
  Select-Object LocalAddress,LocalPort,State,OwningProcess
```

---

## Common issues

### Dashboard shows “Connecting to live metrics…”

| Cause | Fix |
|-------|-----|
| Backend not running | Run `PulseDesk.bat` or `python run.py` in `backend/` |
| Port conflict | Free port 8000 or change bind port |
| First snapshot slow | Wait a few seconds on Windows with many processes |
| Dev UI without API | Start backend before Vite |

### “Backend connection issue” banner

- Confirm `GET /api/health` succeeds.
- If using Vite (`:5173`), ensure proxy target `:8000` is up.
- Hard-refresh the browser.

### WebSocket connects then drops

- Avoid `reload=True` while streaming.
- Check antivirus/firewall local WS interference (rare on localhost).
- UI should auto-fallback to REST polling and reconnect.

### `Access denied` when ending a process

- Expected for protected Windows processes.
- Re-launch backend **as Administrator** only if you intentionally need that privilege.
- Prefer ending user-owned apps first.

### Port 8000 already in use / bind error `10048`

```powershell
Get-NetTCPConnection -LocalPort 8000 |
  Select-Object -ExpandProperty OwningProcess -Unique |
  ForEach-Object { Stop-Process -Id $_ -Force }
```

Then restart `python run.py`.

### Launcher builds forever / npm errors

- Ensure Node.js LTS is installed and on `PATH`.
- Delete `frontend/node_modules` and re-run `npm install`.
- Or prebuild `frontend/dist` on a healthy machine and ship it.

### Charts empty but tiles work

- History buffer may still be filling—wait ~10–20 samples.
- Confirm `/api/history` returns an array.

### CPU stuck at 100% in UI

- May be real load (builds, browser, antivirus).
- Open **Processes**, sort by CPU, identify hogs.
- Idle systems should drop after a few samples (psutil priming).

### Disk critically full warning

This is a real insight, not a false positive. Free space on the reported volume; Windows becomes unstable below ~5–10% free on the system drive.

### Static UI 404 for assets in single-server mode

- Ensure `npm run build` completed.
- Confirm `frontend/dist/assets` exists.
- Restart Uvicorn after building.

---

## Reset procedure

1. Stop Python on port 8000.  
2. Stop Vite if running.  
3. `pip install -r backend/requirements.txt`  
4. `cd frontend && npm install && npm run build`  
5. Launch via `PulseDesk.bat`.

---

## Getting more detail

| Resource | Location |
|----------|----------|
| OpenAPI | http://127.0.0.1:8000/docs |
| Uvicorn console | Terminal running `run.py` |
| Architecture | [architecture.md](architecture.md) |
| API contracts | [api-reference.md](api-reference.md) |
