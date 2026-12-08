# Changelog

All notable changes to PulseDesk are documented in this file.

## [1.0.0] — 2026-12-08

### Added

- FastAPI backend with psutil-based metrics collection
- REST endpoints: health, snapshot, history, system, processes, kill
- WebSocket live stream at `/api/ws/live`
- Rule-based health score and actionable insights engine
- React + TypeScript dashboard (Overview, CPU, Memory, Storage, Network, Processes, Insights, System)
- Live charts via Recharts; process explorer with end/kill
- Windows launchers: `PulseDesk.bat`, `PulseDesk.vbs`, `Launch-PulseDesk.ps1`
- Desktop shortcut support
- Single-server SPA hosting from `frontend/dist`
- Project documentation suite under `docs/`

### Performance

- Snapshot coalescing cache (~0.9s)
- Disk / interface / process sample caches for live path stability

### Known limitations

- Localhost / trusted-operator security model (no auth)
- Process listing can be slower on very busy Windows hosts
- No durable audit log for kill actions
