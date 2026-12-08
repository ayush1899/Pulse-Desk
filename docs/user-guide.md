# User Guide

## 1. Opening PulseDesk

| Method | Action |
|--------|--------|
| Desktop | Double-click **PulseDesk** shortcut |
| Project folder | Double-click `PulseDesk.bat` or `PulseDesk.vbs` |
| Browser (already running) | Open http://127.0.0.1:8000 (prod) or http://127.0.0.1:5173 (dev) |

The sidebar **Live stream** pill turns green when metrics are flowing.

## 2. Navigation

| Section | What you see | When to use it |
|---------|--------------|----------------|
| **Overview** | Score, vitals, dual trend, top concerns | Daily glance |
| **CPU** | History + per-core grid | Investigate heat / lag |
| **Memory** | RAM/swap tiles + trends | Thrashing / slowdowns |
| **Storage** | Volume fill + disk IO | Low space / slow disk |
| **Network** | Bandwidth + NIC list | Connectivity / saturation |
| **Processes** | Sortable table + End | Kill heavy apps |
| **Insights & Fixes** | Full recommendation list | Guided remediation |
| **System** | Host identity, uptime, battery | Inventory / context |

Top chips show **health score**, **uptime**, **process count**, and live/poll mode.

## 3. Health score

| Score | Label | Meaning |
|-------|-------|---------|
| 90–100 | Excellent | No significant pressure |
| 75–89 | Good | Healthy with minor notes |
| 55–74 | Fair | Watch warnings |
| 35–54 | Poor | Act soon |
| 0–34 | Critical | Immediate attention |

Score is rule-based (not ML). Critical disk/CPU/RAM events deduct more points.

## 4. Insights & fixes

Each insight includes:

1. **Severity** — critical / warning / info / good  
2. **What happened** — description with metric context  
3. **What to do** — concrete remediation text  

Example (storage):

> **Disk almost full: C:\\**  
> C:\\ is 97% full — only 3.2 GB free.  
> **Fix:** Delete large unused files, empty Recycle Bin, clear `%TEMP%`, uninstall unused programs.

## 5. Process explorer workflow

1. Open **Processes**.
2. Sort by **cpu** or **memory**.
3. Identify unexpected consumers.
4. Click **End**.
5. Confirm graceful terminate, or choose force kill.

**Caution**

- Do not end unknown `SYSTEM` / critical Windows processes.
- Access denied → re-run backend as Administrator if you truly need to stop that PID.
- Ending your IDE or browser session can close PulseDesk itself.

## 6. Reading charts

- **X-axis** — sample time  
- **Y-axis** — percent (CPU/RAM) or bytes/sec (disk/network)  
- Hover tooltips show exact values  
- Gaps may appear briefly during reconnects  

## 7. Typical operator playbooks

### Machine feels slow

1. Overview → check score and priority concerns.  
2. CPU / Memory trends → confirm sustained pressure.  
3. Processes → end non-essential hogs.  
4. Insights → follow remaining recommendations.

### Disk warnings

1. Storage → confirm which volume is full.  
2. Free space (cleanup, move media, uninstall).  
3. Re-check Overview score after cleanup.

### Network oddities

1. Network → check error/drop counters and interface UP/DOWN.  
2. Insights → follow NIC/driver guidance if present.

## 8. Keyboard / accessibility notes

- Primary navigation uses standard buttons (keyboard-focusable).
- Charts are visual; numeric tiles duplicate key percentages.
- Destructive actions (End process) always require confirmation dialogs.

Next: [Troubleshooting](troubleshooting.md) · [Security & Operations](security-and-operations.md)
