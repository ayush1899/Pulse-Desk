# PulseDesk Documentation

**PulseDesk** is a live system-health monitoring web application. It collects host metrics with a Python backend, streams them to a React dashboard, scores system health, and recommends fixes.

| Document | Description |
|----------|-------------|
| [Getting Started](getting-started.md) | Prerequisites, install, run, launcher |
| [Architecture](architecture.md) | System design, diagrams, data flow |
| [User Guide](user-guide.md) | Dashboard features and workflows |
| [API Reference](api-reference.md) | REST + WebSocket contracts |
| [Backend Guide](backend.md) | Services, collectors, insights engine |
| [Frontend Guide](frontend.md) | UI structure, hooks, charts |
| [Deployment](deployment.md) | Dev vs production, packaging |
| [Security & Operations](security-and-operations.md) | Hardening, privileges, ops notes |
| [Troubleshooting](troubleshooting.md) | Common failures and fixes |
| [Changelog](changelog.md) | Version history |

---

## Quick facts

| Item | Value |
|------|--------|
| Product name | PulseDesk |
| Version | 1.0.0 |
| Backend | Python 3.10+ · FastAPI · psutil · Uvicorn |
| Frontend | React 19 · TypeScript · Vite · Recharts |
| Default API | `http://127.0.0.1:8000` |
| Dev UI | `http://127.0.0.1:5173` |
| Live stream | WebSocket `/api/ws/live` (~1.5s) |
| Platform | Windows (primary), cross-platform metrics via psutil |

## One-line description

Live CPU, memory, disk, network, and process monitoring with charts, a health score, and actionable remediation guidance—in a single interactive dashboard.
