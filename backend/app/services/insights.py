from __future__ import annotations

from app.models import (
    BatteryMetrics,
    CpuMetrics,
    DiskPartition,
    HealthInsight,
    MemoryMetrics,
    NetworkIO,
    ProcessInfo,
)


def compute_health_score(
    cpu: CpuMetrics,
    memory: MemoryMetrics,
    disks: list[DiskPartition],
    battery: BatteryMetrics | None,
    top_processes: list[ProcessInfo],
) -> tuple[int, list[HealthInsight]]:
    """Derive a 0–100 health score and actionable insights."""
    insights: list[HealthInsight] = []
    deductions = 0

    # --- CPU ---
    if cpu.percent >= 95:
        deductions += 25
        insights.append(
            HealthInsight(
                id="cpu-critical",
                severity="critical",
                category="CPU",
                title="CPU is critically saturated",
                description=f"Overall CPU usage is at {cpu.percent:.0f}%. The system may become unresponsive.",
                recommendation=(
                    "Identify heavy processes in the Processes tab and close unused apps. "
                    "If this persists, check for malware, runaway scripts, or background updates."
                ),
                metric_value=cpu.percent,
                metric_label="CPU %",
            )
        )
    elif cpu.percent >= 80:
        deductions += 12
        insights.append(
            HealthInsight(
                id="cpu-high",
                severity="warning",
                category="CPU",
                title="High CPU usage",
                description=f"CPU is running at {cpu.percent:.0f}%, which can slow apps and increase heat.",
                recommendation=(
                    "Sort processes by CPU and pause or quit non-essential workloads. "
                    "Consider closing browser tabs with heavy media or developer tools."
                ),
                metric_value=cpu.percent,
                metric_label="CPU %",
            )
        )
    else:
        insights.append(
            HealthInsight(
                id="cpu-ok",
                severity="good",
                category="CPU",
                title="CPU load is healthy",
                description=f"Current CPU usage is {cpu.percent:.0f}% across {cpu.count_logical} logical cores.",
                recommendation="No action needed. Keep an eye on spikes during intensive tasks.",
                metric_value=cpu.percent,
                metric_label="CPU %",
            )
        )

    hot_cores = [i for i, p in enumerate(cpu.per_core) if p >= 98]
    if len(hot_cores) >= max(1, cpu.count_logical // 2) and cpu.percent < 80:
        deductions += 8
        insights.append(
            HealthInsight(
                id="cpu-imbalance",
                severity="warning",
                category="CPU",
                title="Uneven core utilization",
                description=f"{len(hot_cores)} cores are pinned near 100% while overall load looks moderate.",
                recommendation=(
                    "A single-threaded app may be bottlenecked. Check process affinity "
                    "or upgrade/replace the app if performance matters."
                ),
                metric_value=float(len(hot_cores)),
                metric_label="Hot cores",
            )
        )

    # --- Memory ---
    if memory.percent >= 92:
        deductions += 25
        insights.append(
            HealthInsight(
                id="ram-critical",
                severity="critical",
                category="Memory",
                title="Memory almost exhausted",
                description=(
                    f"RAM is at {memory.percent:.0f}% "
                    f"({_fmt_bytes(memory.used)} of {_fmt_bytes(memory.total)})."
                ),
                recommendation=(
                    "Close memory-heavy apps (browsers, IDEs, VMs). "
                    "If swap is thrashing, reboot or add more RAM. "
                    "Use the Processes tab to find the largest RSS consumers."
                ),
                metric_value=memory.percent,
                metric_label="RAM %",
            )
        )
    elif memory.percent >= 80:
        deductions += 12
        insights.append(
            HealthInsight(
                id="ram-high",
                severity="warning",
                category="Memory",
                title="Elevated memory pressure",
                description=f"RAM usage is {memory.percent:.0f}%. Performance may degrade soon.",
                recommendation=(
                    "Free memory by closing unused applications and browser tabs. "
                    "Disable startup programs you rarely use."
                ),
                metric_value=memory.percent,
                metric_label="RAM %",
            )
        )
    else:
        insights.append(
            HealthInsight(
                id="ram-ok",
                severity="good",
                category="Memory",
                title="Memory usage looks good",
                description=(
                    f"{memory.percent:.0f}% used — "
                    f"{_fmt_bytes(memory.available)} available of {_fmt_bytes(memory.total)}."
                ),
                recommendation="No action needed.",
                metric_value=memory.percent,
                metric_label="RAM %",
            )
        )

    if memory.swap_total > 0 and memory.swap_percent >= 60:
        deductions += 10
        insights.append(
            HealthInsight(
                id="swap-high",
                severity="warning",
                category="Memory",
                title="Heavy swap usage",
                description=f"Swap is {memory.swap_percent:.0f}% used, which slows the system dramatically.",
                recommendation=(
                    "Close apps to free RAM so the OS can stop paging to disk. "
                    "Persistent swap pressure usually means you need more physical memory."
                ),
                metric_value=memory.swap_percent,
                metric_label="Swap %",
            )
        )

    # --- Disk ---
    for disk in disks:
        if disk.percent >= 95:
            deductions += 20
            insights.append(
                HealthInsight(
                    id=f"disk-critical-{disk.mountpoint}",
                    severity="critical",
                    category="Storage",
                    title=f"Disk almost full: {disk.mountpoint}",
                    description=(
                        f"{disk.mountpoint} ({disk.device}) is {disk.percent:.0f}% full — "
                        f"only {_fmt_bytes(disk.free)} free."
                    ),
                    recommendation=(
                        "Delete large unused files, empty Recycle Bin, clear temp folders "
                        "(%TEMP%), and uninstall unused programs. Low free space can break updates and apps."
                    ),
                    metric_value=disk.percent,
                    metric_label="Disk %",
                )
            )
        elif disk.percent >= 85:
            deductions += 8
            insights.append(
                HealthInsight(
                    id=f"disk-high-{disk.mountpoint}",
                    severity="warning",
                    category="Storage",
                    title=f"Low free space on {disk.mountpoint}",
                    description=f"{disk.percent:.0f}% used with {_fmt_bytes(disk.free)} remaining.",
                    recommendation=(
                        "Move large media/archives off this drive and run Disk Cleanup. "
                        "Aim to keep at least 15–20% free for OS and SSD health."
                    ),
                    metric_value=disk.percent,
                    metric_label="Disk %",
                )
            )

    if not any(i.category == "Storage" and i.severity in ("critical", "warning") for i in insights):
        if disks:
            fullest = max(disks, key=lambda d: d.percent)
            insights.append(
                HealthInsight(
                    id="disk-ok",
                    severity="good",
                    category="Storage",
                    title="Storage capacity is healthy",
                    description=(
                        f"Fullest volume is {fullest.mountpoint} at {fullest.percent:.0f}% "
                        f"({_fmt_bytes(fullest.free)} free)."
                    ),
                    recommendation="No action needed. Schedule periodic cleanup.",
                    metric_value=fullest.percent,
                    metric_label="Disk %",
                )
            )

    # --- Battery ---
    if battery and battery.percent is not None:
        if battery.percent <= 15 and not battery.power_plugged:
            deductions += 10
            insights.append(
                HealthInsight(
                    id="battery-low",
                    severity="critical",
                    category="Power",
                    title="Battery critically low",
                    description=f"Battery is at {battery.percent:.0f}% and unplugged.",
                    recommendation="Plug in the charger immediately to avoid unexpected shutdown and data loss.",
                    metric_value=battery.percent,
                    metric_label="Battery %",
                )
            )
        elif battery.percent <= 30 and not battery.power_plugged:
            deductions += 5
            insights.append(
                HealthInsight(
                    id="battery-warn",
                    severity="warning",
                    category="Power",
                    title="Battery running low",
                    description=f"Battery is at {battery.percent:.0f}% on battery power.",
                    recommendation="Connect AC power soon, or enable battery saver mode.",
                    metric_value=battery.percent,
                    metric_label="Battery %",
                )
            )

    # --- Process outliers ---
    if top_processes:
        hog = top_processes[0]
        if hog.cpu_percent >= 50:
            deductions += 5
            insights.append(
                HealthInsight(
                    id="proc-cpu-hog",
                    severity="info",
                    category="Processes",
                    title=f"Top CPU consumer: {hog.name}",
                    description=f"PID {hog.pid} is using ~{hog.cpu_percent:.0f}% CPU.",
                    recommendation=(
                        f"If '{hog.name}' is unexpected, investigate or end the process from the Processes tab. "
                        "Legitimate compilers, renders, and updates can also spike CPU temporarily."
                    ),
                    metric_value=hog.cpu_percent,
                    metric_label="CPU %",
                )
            )

        mem_hogs = sorted(top_processes, key=lambda p: p.memory_percent, reverse=True)
        if mem_hogs and mem_hogs[0].memory_percent >= 15:
            m = mem_hogs[0]
            insights.append(
                HealthInsight(
                    id="proc-mem-hog",
                    severity="info",
                    category="Processes",
                    title=f"Top memory consumer: {m.name}",
                    description=f"PID {m.pid} holds ~{m.memory_percent:.1f}% of RAM ({_fmt_bytes(m.memory_rss)}).",
                    recommendation=(
                        f"Restart '{m.name}' if it has grown over time (memory leak). "
                        "Browsers often improve after closing unused profiles/tabs."
                    ),
                    metric_value=m.memory_percent,
                    metric_label="RAM %",
                )
            )

    score = max(0, min(100, 100 - deductions))
    # Prefer actionable items first
    severity_order = {"critical": 0, "warning": 1, "info": 2, "good": 3}
    insights.sort(key=lambda i: severity_order[i.severity])
    return score, insights


def network_insights(network: NetworkIO) -> list[HealthInsight]:
    tips: list[HealthInsight] = []
    if network.errin + network.errout > 100:
        tips.append(
            HealthInsight(
                id="net-errors",
                severity="warning",
                category="Network",
                title="Network interface errors detected",
                description=(
                    f"In errors: {network.errin}, out errors: {network.errout}. "
                    "This can indicate cable, driver, or hardware issues."
                ),
                recommendation=(
                    "Reseat cables, update NIC drivers, and try another port/adapter. "
                    "Wi-Fi: move closer to the AP or switch bands."
                ),
            )
        )
    if network.dropin + network.dropout > 500:
        tips.append(
            HealthInsight(
                id="net-drops",
                severity="warning",
                category="Network",
                title="Packet drops observed",
                description=f"Dropped in: {network.dropin}, dropped out: {network.dropout}.",
                recommendation=(
                    "Check for congested Wi-Fi, overloaded VPN, or firewall filters. "
                    "Restart the adapter if drops keep climbing."
                ),
            )
        )
    return tips


def _fmt_bytes(n: int | float) -> str:
    value = float(n)
    for unit in ("B", "KB", "MB", "GB", "TB"):
        if abs(value) < 1024:
            return f"{value:.1f} {unit}"
        value /= 1024
    return f"{value:.1f} PB"
