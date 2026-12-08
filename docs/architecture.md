# Architecture & Technical Design

## 1. Goals

PulseDesk is designed to be a **local, one-stop system health console** that:

1. Collects host metrics with low overhead.
2. Streams them live to an interactive UI.
3. Derives a **health score** and **actionable insights**.
4. Allows operators to inspect and end runaway processes.
5. Runs in **dev (split)** or **production (single server)** mode.

## 2. High-level architecture

```mermaid
flowchart LR
  subgraph Host["Local Machine"]
    OS["OS / Kernel / Hardware"]
    PS["psutil"]
    BE["FastAPI Backend<br/>Uvicorn :8000"]
    COL["MetricsCollector"]
    INS["Insights Engine"]
    HIST["History Ring Buffer"]
    UI["React Dashboard"]
  end

  OS --> PS
  PS --> COL
  COL --> INS
  COL --> HIST
  COL --> BE
  INS --> BE
  HIST --> BE
  BE <-->|"REST /api/*"| UI
  BE <-->|"WebSocket /api/ws/live"| UI
```

### Components

| Layer | Component | Responsibility |
|-------|-----------|----------------|
| Data source | OS via **psutil** | CPU, memory, disk, network, battery, processes |
| Domain | **MetricsCollector** | Snapshot assembly, IO rates, caching |
| Domain | **Insights Engine** | Score + recommendations |
| Domain | **MetricsHistory** | Time-series samples for charts |
| API | FastAPI routers | REST + WebSocket |
| Presentation | React SPA | Panels, charts, process actions |
| Delivery | Vite (dev) / Static dist (prod) | Asset serving |

## 3. Deployment topologies

### 3.1 Development (two processes)

```mermaid
flowchart TB
  Browser["Browser :5173"]
  Vite["Vite Dev Server :5173"]
  API["Uvicorn FastAPI :8000"]
  Host["Host metrics via psutil"]

  Browser --> Vite
  Vite -->|"proxy /api + WS"| API
  API --> Host
```

- Hot Module Replacement for UI.
- CORS open for local development.
- Proxy configured in `frontend/vite.config.ts`.

### 3.2 Production-style (single process)

```mermaid
flowchart TB
  Browser["Browser :8000"]
  API["Uvicorn FastAPI :8000"]
  Dist["frontend/dist static SPA"]
  Host["Host metrics via psutil"]

  Browser --> API
  API --> Dist
  API --> Host
```

- `npm run build` produces `frontend/dist`.
- `app/main.py` mounts `/assets` and serves SPA fallback.
- Launcher (`PulseDesk.bat`) uses this path.

## 4. Backend structure

```text
backend/app/
├── main.py                 # App factory, CORS, static SPA
├── models.py               # Pydantic contracts
├── routers/
│   ├── metrics.py          # /api/snapshot, history, system, ws/live
│   └── processes.py        # /api/processes, /kill
└── services/
    ├── collector.py        # MetricsCollector (core)
    ├── history.py          # Ring buffer (maxlen 180)
    └── insights.py         # Health score + recommendations
```

### 4.1 Metrics collection pipeline

```mermaid
sequenceDiagram
  participant WS as WebSocket Client
  participant API as FastAPI
  participant C as MetricsCollector
  participant P as psutil
  participant I as Insights Engine
  participant H as History

  WS->>API: connect /api/ws/live
  loop every ~1.5s
    API->>C: collect_snapshot()
    C->>C: return cached snapshot if &lt; 0.9s old
    C->>P: cpu / virtual_memory / disk / net / battery
    C->>P: process sample (cached ~4s)
    C->>I: compute_health_score(...)
    C->>H: append HistoryPoint
    C-->>API: Snapshot JSON
    API-->>WS: snapshot frame
  end
```

### 4.2 Caching strategy

| Cache | TTL (approx.) | Why |
|-------|----------------|-----|
| Full snapshot | 0.9 s | Collapse concurrent WS/REST stampede |
| Disk partitions | 8 s | Mount enumeration can be slow on Windows |
| Network interfaces | 10 s | Relatively static |
| Top processes (insights) | 4 s | Process iteration is expensive |

IO rate counters (disk/net bytes per second) use previous sample + elapsed time under a dedicated lock.

### 4.3 Insights & scoring

`services/insights.py` applies rule-based deductions from a base of **100**:

| Signal | Example thresholds | Severity |
|--------|--------------------|----------|
| CPU % | ≥80 warning, ≥95 critical | CPU |
| RAM % | ≥80 warning, ≥92 critical | Memory |
| Swap % | ≥60 warning | Memory |
| Disk % | ≥85 warning, ≥95 critical | Storage |
| Battery | ≤30 / ≤15 unplugged | Power |
| NIC errors / drops | elevated counters | Network |
| Process hogs | high CPU/RAM outliers | Processes (info) |

Output:

- `health_score` ∈ [0, 100]
- Ordered `insights[]` with `title`, `description`, `recommendation`

## 5. Frontend structure

```text
frontend/src/
├── App.tsx                 # Shell, view routing, top bar
├── api/
│   ├── client.ts           # fetch + WS URL helpers
│   └── types.ts            # Shared TypeScript contracts
├── hooks/
│   ├── useLiveMetrics.ts   # WS + REST fallback + history
│   └── useProcesses.ts     # Process table polling + kill
├── components/
│   ├── Sidebar.tsx
│   ├── charts/LiveAreaChart.tsx
│   ├── ui/                 # HealthScore, StatTile
│   └── panels/             # Overview, CPU, Memory, ...
├── utils/format.ts
└── index.css               # Design system tokens
```

### 5.1 Live data path (UI)

```mermaid
flowchart TB
  subgraph Hook["useLiveMetrics"]
    Init["GET /snapshot + /history"]
    WS["WebSocket /api/ws/live"]
    Poll["REST poll fallback 2s"]
    State["snapshot + history state"]
  end

  Init --> State
  WS -->|onmessage| State
  WS -->|onclose| Poll
  Poll --> State
  State --> Panels["Overview / CPU / Memory / ..."]
```

- On WS failure, exponential reconnect + REST polling keeps the UI alive.
- History is capped (~120 points) for chart performance.

### 5.2 View map

| View ID | Panel | Primary data |
|---------|-------|--------------|
| `overview` | OverviewPanel | Snapshot + history + top insights |
| `cpu` | CpuPanel | Per-core bars + CPU trend |
| `memory` | MemoryPanel | RAM/swap tiles + trend |
| `storage` | StoragePanel | Volumes + disk IO chart |
| `network` | NetworkPanel | Throughput + interfaces |
| `processes` | ProcessesPanel | `/api/processes` + kill |
| `insights` | InsightsPanel | Full recommendation list |
| `system` | SystemPanel | `/api/system` + battery |

## 6. Data model (core)

```mermaid
classDiagram
  class Snapshot {
    float timestamp
    CpuMetrics cpu
    MemoryMetrics memory
    DiskPartition[] disks
    DiskIO disk_io
    NetworkIO network
    NetworkInterface[] interfaces
    BatteryMetrics battery
    int process_count
    int health_score
    HealthInsight[] insights
  }

  class HealthInsight {
    string id
    string severity
    string category
    string title
    string description
    string recommendation
  }

  class HistoryPoint {
    float timestamp
    float cpu_percent
    float memory_percent
    float swap_percent
    float disk_read_bps
    float disk_write_bps
    float net_sent_bps
    float net_recv_bps
  }

  Snapshot --> HealthInsight
```

Pydantic models live in `backend/app/models.py`; TypeScript mirrors them in `frontend/src/api/types.ts`.

## 7. Technology choices

| Decision | Choice | Rationale |
|----------|--------|-----------|
| API framework | FastAPI | Typed contracts, OpenAPI, native WebSockets |
| Metrics | psutil | Mature cross-platform host introspection |
| UI | React + TypeScript | Component model, type safety |
| Charts | Recharts | Declarative SVG charts, good DX |
| Bundler | Vite | Fast HMR and production builds |
| Transport | WebSocket + REST | Live stream with resilient fallback |
| Packaging | Local launcher scripts | Zero cloud dependency for personal use |

## 8. Non-functional properties

| Concern | Approach |
|---------|----------|
| Latency | Snapshot/process/disk caches; thread offload for WS collect |
| Reliability | REST fallback if WS drops |
| Observability | `/api/health`, OpenAPI `/docs` |
| Security boundary | Localhost by default; process kill requires OS permissions |
| Extensibility | Routers + services; panel-per-view UI |

## 9. Design constraints & trade-offs

1. **Local-first** — no remote agent fleet; one host per instance.
2. **Rule-based insights** — explainable and offline; not ML-based.
3. **Windows process cost** — full process scans are deferred/cached.
4. **No auth in v1** — intended for trusted local use (see Security doc).

Next: [API Reference](api-reference.md) · [Backend Guide](backend.md)
