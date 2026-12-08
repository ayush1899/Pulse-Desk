# Frontend Guide

## Stack

| Library | Role |
|---------|------|
| React 19 | UI components |
| TypeScript | Static typing |
| Vite 8 | Dev server + production bundler |
| Recharts | Area charts / legends / tooltips |
| Lucide React | Icons |

## Scripts

```powershell
cd frontend
npm install
npm run dev      # http://127.0.0.1:5173
npm run build    # output -> dist/
npm run preview  # preview production build
```

## Vite proxy

`vite.config.ts` proxies:

- `/api` → `http://127.0.0.1:8000`
- WebSocket upgrade enabled (`ws: true`)

In production (served by FastAPI), the browser talks to the same origin—no proxy needed.

## Application shell

`App.tsx` owns:

- Active view (`ViewId`)
- Live metrics hook
- System info fetch
- Conditional panel rendering
- Connection error banner

`Sidebar.tsx` provides branded navigation and live status.

## State & data hooks

### `useLiveMetrics`

1. Bootstrap with `GET /api/snapshot` + `GET /api/history`
2. Open `WS /api/ws/live`
3. On each frame, update `snapshot` and append history
4. On close/error: poll REST every 2s and reconnect with backoff

### `useProcesses`

- Enabled only when Processes view is active
- Polls every 3s
- Exposes `endProcess(pid, force)`

## UI design system

Tokens live in `src/index.css`:

| Token | Role |
|-------|------|
| `--bg-*` | Layered dark surfaces |
| `--accent` / `--accent-2` | Teal / sky highlights |
| `--good` / `--warn` / `--danger` | Status colors |
| `--font` / `--mono` | IBM Plex Sans / Mono |

Layout principles:

- Sidebar + main content grid
- Metric tiles for glanceable KPIs
- Panels for charts and tables
- Responsive breakpoints at ~1200px and ~900px

## Adding a new panel

1. Create `components/panels/MyPanel.tsx`
2. Add a `ViewId` in `api/types.ts`
3. Register nav item in `Sidebar.tsx`
4. Wire title/blurb + render branch in `App.tsx`
5. Fetch any new API fields via hooks/client

## Formatting helpers

`utils/format.ts`:

- `formatBytes`, `formatRate`, `formatPercent`
- `formatUptime`, `formatTime`
- `healthLabel`, `healthTone`
- `clsx`

Next: [Deployment](deployment.md) · [Architecture](architecture.md)
