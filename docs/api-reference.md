# API Reference

Base URL (default): `http://127.0.0.1:8000`

Interactive docs: `http://127.0.0.1:8000/docs` (Swagger) · `http://127.0.0.1:8000/redoc`

All JSON field names use **snake_case**.

---

## Health

### `GET /api/health`

Liveness probe for launchers and load balancers.

**Response `200`**

```json
{
  "status": "ok",
  "service": "system-health-monitor"
}
```

---

## Metrics

### `GET /api/snapshot`

Returns a full live metrics snapshot including health score and insights.

**Response `200`** — `Snapshot`

| Field | Type | Description |
|-------|------|-------------|
| `timestamp` | number | Unix seconds |
| `cpu` | object | Overall + per-core utilization |
| `memory` | object | RAM + swap |
| `disks` | array | Mounted volumes |
| `disk_io` | object\|null | Cumulative + rate counters |
| `network` | object | Cumulative + rate counters |
| `interfaces` | array | NIC status + addresses |
| `battery` | object\|null | Laptop battery if present |
| `process_count` | number | Approximate running process count |
| `health_score` | number | 0–100 |
| `insights` | array | Prioritized recommendations |

**CPU object**

| Field | Type |
|-------|------|
| `percent` | number |
| `per_core` | number[] |
| `frequency_mhz` | number\|null |
| `count_logical` | number |
| `count_physical` | number\|null |
| `load_avg` | number[]\|null |

**Memory object**

| Field | Type |
|-------|------|
| `total`, `available`, `used` | number (bytes) |
| `percent` | number |
| `swap_total`, `swap_used` | number (bytes) |
| `swap_percent` | number |

**Insight object**

| Field | Type | Notes |
|-------|------|-------|
| `id` | string | Stable rule id |
| `severity` | string | `critical` \| `warning` \| `info` \| `good` |
| `category` | string | e.g. CPU, Memory, Storage |
| `title` | string | Short headline |
| `description` | string | What was detected |
| `recommendation` | string | What to do |
| `metric_value` | number\|null | Optional numeric context |
| `metric_label` | string\|null | e.g. `CPU %` |

---

### `GET /api/history`

Time-series points for charts.

| Query | Type | Default | Constraints |
|-------|------|---------|-------------|
| `limit` | int | `120` | 1–500 |

**Response `200`** — `HistoryPoint[]`

| Field | Type |
|-------|------|
| `timestamp` | number |
| `cpu_percent` | number |
| `memory_percent` | number |
| `swap_percent` | number |
| `disk_read_bps` | number |
| `disk_write_bps` | number |
| `net_sent_bps` | number |
| `net_recv_bps` | number |

Server keeps a ring buffer (default maxlen **180**).

---

### `GET /api/system`

Static / slowly changing host identity.

**Response `200`** — `SystemInfo`

| Field | Type |
|-------|------|
| `hostname` | string |
| `platform` | string |
| `platform_release` | string |
| `platform_version` | string |
| `architecture` | string |
| `processor` | string |
| `boot_time` | number (unix) |
| `uptime_seconds` | number |
| `python_version` | string |
| `users` | string[] |

---

### `WS /api/ws/live`

Live push channel.

**Client**

```text
ws://127.0.0.1:8000/api/ws/live
```

(Use `wss://` if the page is served over HTTPS.)

**Server → client**

- Text frames containing one `Snapshot` JSON object each.
- Cadence ≈ **1.5 seconds**.
- Collection runs in a worker thread (`asyncio.to_thread`).

**Lifecycle**

| Event | Behavior |
|-------|----------|
| Client disconnect | Handler exits cleanly |
| Server cancel/reload | Connection closed; client should reconnect |
| Collect error | Connection closed; UI falls back to REST |

---

## Processes

### `GET /api/processes`

| Query | Type | Default | Allowed |
|-------|------|---------|---------|
| `limit` | int | `40` | 1–200 |
| `sort_by` | string | `cpu` | `cpu`, `memory`, `name`, `pid` |

**Response `200`** — `ProcessInfo[]`

| Field | Type |
|-------|------|
| `pid` | number |
| `name` | string |
| `username` | string\|null |
| `status` | string |
| `cpu_percent` | number |
| `memory_percent` | number |
| `memory_rss` | number (bytes) |
| `create_time` | number\|null |
| `num_threads` | number\|null |
| `cmdline` | string\|null |

Note: This endpoint primes CPU percentages with a short sample interval and is heavier than `/api/snapshot`.

---

### `POST /api/processes/kill`

Terminate a process.

**Request body**

```json
{
  "pid": 1234,
  "force": false
}
```

| Field | Type | Default | Meaning |
|-------|------|---------|---------|
| `pid` | int | required | Target PID |
| `force` | bool | `false` | `terminate` then escalate; `true` uses kill |

**Response `200`** — `ActionResult`

```json
{
  "success": true,
  "message": "Ended process chrome.exe (PID 1234).",
  "details": { "pid": 1234, "force": false }
}
```

Failure examples:

- Process already exited
- Access denied (needs elevation on Windows for protected processes)

---

## Error handling

| Situation | Typical result |
|-----------|----------------|
| Unknown route (API) | FastAPI `404` |
| Validation error | `422` with detail |
| Process access denied | `200` with `success: false` (business result) |
| Server down | Browser/network error; UI shows connection banner |

---

## Example: curl

```powershell
Invoke-RestMethod http://127.0.0.1:8000/api/health
Invoke-RestMethod http://127.0.0.1:8000/api/snapshot | Select-Object health_score, process_count
Invoke-RestMethod "http://127.0.0.1:8000/api/processes?limit=10&sort_by=memory"
Invoke-RestMethod http://127.0.0.1:8000/api/processes/kill -Method POST -ContentType "application/json" -Body '{"pid":1234,"force":false}'
```

Next: [Backend Guide](backend.md) · [Frontend Guide](frontend.md)
