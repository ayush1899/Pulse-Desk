from __future__ import annotations

import platform
import socket
import time
from threading import Lock
from typing import Any

import psutil

from app.models import (
    BatteryMetrics,
    CpuMetrics,
    DiskIO,
    DiskPartition,
    HistoryPoint,
    MemoryMetrics,
    NetworkInterface,
    NetworkIO,
    ProcessInfo,
    Snapshot,
    SystemInfo,
)
from app.services.history import history
from app.services.insights import compute_health_score, network_insights


class MetricsCollector:
    """Collect live system metrics with rate calculations."""

    def __init__(self) -> None:
        self._io_lock = Lock()
        self._cache_lock = Lock()
        self._collect_lock = Lock()
        self._prev_disk: Any | None = None
        self._prev_net: Any | None = None
        self._prev_time: float | None = None
        self._disk_cache: list[DiskPartition] = []
        self._disk_cache_at = 0.0
        self._proc_cache: list[ProcessInfo] = []
        self._proc_cache_at = 0.0
        self._iface_cache: list[NetworkInterface] = []
        self._iface_cache_at = 0.0
        self._last_snapshot: Snapshot | None = None
        self._last_snapshot_at = 0.0

        psutil.cpu_percent(interval=None)
        psutil.cpu_percent(interval=None, percpu=True)
        self._prev_disk = psutil.disk_io_counters()
        self._prev_net = psutil.net_io_counters()
        self._prev_time = time.time()

    def collect_snapshot(self) -> Snapshot:
        now = time.time()
        with self._cache_lock:
            if self._last_snapshot and now - self._last_snapshot_at < 0.9:
                return self._last_snapshot

        with self._collect_lock:
            now = time.time()
            with self._cache_lock:
                if self._last_snapshot and now - self._last_snapshot_at < 0.9:
                    return self._last_snapshot

            snapshot = self._collect_snapshot_unlocked(now)
            with self._cache_lock:
                self._last_snapshot = snapshot
                self._last_snapshot_at = now
            return snapshot

    def _collect_snapshot_unlocked(self, now: float) -> Snapshot:
        cpu = self._cpu()
        memory = self._memory()
        disks = self._disks_cached(now)
        with self._io_lock:
            disk_io = self._disk_io(now)
            network = self._network(now)
            self._prev_time = now
        interfaces = self._interfaces_cached(now)
        battery = self._battery()
        processes = self._top_processes_cached(now, limit=8)
        score, insights = compute_health_score(cpu, memory, disks, battery, processes)
        insights = insights + network_insights(network)

        history.add(
            HistoryPoint(
                timestamp=now,
                cpu_percent=cpu.percent,
                memory_percent=memory.percent,
                swap_percent=memory.swap_percent,
                disk_read_bps=disk_io.read_bytes_per_sec if disk_io else 0,
                disk_write_bps=disk_io.write_bytes_per_sec if disk_io else 0,
                net_sent_bps=network.bytes_sent_per_sec,
                net_recv_bps=network.bytes_recv_per_sec,
            )
        )

        return Snapshot(
            timestamp=now,
            cpu=cpu,
            memory=memory,
            disks=disks,
            disk_io=disk_io,
            network=network,
            interfaces=interfaces,
            battery=battery,
            process_count=len(psutil.pids()),
            health_score=score,
            insights=insights,
        )

    def system_info(self) -> SystemInfo:
        boot = psutil.boot_time()
        uname = platform.uname()
        users: list[str] = []
        try:
            users = sorted({u.name for u in psutil.users() if u.name})
        except Exception:
            users = []
        return SystemInfo(
            hostname=socket.gethostname(),
            platform=uname.system,
            platform_release=uname.release,
            platform_version=uname.version,
            architecture=uname.machine,
            processor=uname.processor or platform.processor() or "Unknown",
            boot_time=boot,
            uptime_seconds=time.time() - boot,
            python_version=platform.python_version(),
            users=users,
        )

    def _top_processes_cached(self, now: float, limit: int = 12) -> list[ProcessInfo]:
        with self._cache_lock:
            if now - self._proc_cache_at < 4.0 and self._proc_cache:
                return self._proc_cache[:limit]
        rows = self._top_processes_fast(limit=limit)
        with self._cache_lock:
            self._proc_cache = rows
            self._proc_cache_at = now
        return rows

    def _top_processes_fast(self, limit: int = 12) -> list[ProcessInfo]:
        # Prefer memory_percent only — avoids expensive memory_info lookups on Windows.
        rows: list[ProcessInfo] = []
        for proc in psutil.process_iter(["pid", "name", "memory_percent", "cpu_percent"]):
            try:
                info = proc.info
                rows.append(
                    ProcessInfo(
                        pid=info["pid"],
                        name=info.get("name") or "unknown",
                        status="running",
                        cpu_percent=float(info.get("cpu_percent") or 0.0),
                        memory_percent=float(info.get("memory_percent") or 0.0),
                        memory_rss=0,
                    )
                )
            except (psutil.NoSuchProcess, psutil.AccessDenied, psutil.ZombieProcess):
                continue
        rows.sort(key=lambda p: (p.cpu_percent, p.memory_percent), reverse=True)
        return rows[:limit]

    def list_processes(self, limit: int = 50, sort_by: str = "cpu") -> list[ProcessInfo]:
        rows: list[ProcessInfo] = []
        for proc in psutil.process_iter(["pid", "name"]):
            try:
                proc.cpu_percent(interval=None)
            except (psutil.NoSuchProcess, psutil.AccessDenied, psutil.ZombieProcess):
                continue

        time.sleep(0.05)

        for proc in psutil.process_iter(
            [
                "pid",
                "name",
                "username",
                "status",
                "memory_percent",
                "memory_info",
                "create_time",
                "num_threads",
            ]
        ):
            try:
                info = proc.info
                mem = info.get("memory_info")
                rows.append(
                    ProcessInfo(
                        pid=info["pid"],
                        name=info.get("name") or "unknown",
                        username=info.get("username"),
                        status=str(info.get("status") or "unknown"),
                        cpu_percent=float(proc.cpu_percent(interval=None) or 0.0),
                        memory_percent=float(info.get("memory_percent") or 0.0),
                        memory_rss=int(mem.rss) if mem else 0,
                        create_time=info.get("create_time"),
                        num_threads=info.get("num_threads"),
                        cmdline=None,
                    )
                )
            except (psutil.NoSuchProcess, psutil.AccessDenied, psutil.ZombieProcess):
                continue

        key_map = {
            "cpu": lambda p: p.cpu_percent,
            "memory": lambda p: p.memory_percent,
            "name": lambda p: p.name.lower(),
            "pid": lambda p: p.pid,
        }
        key = key_map.get(sort_by, key_map["cpu"])
        reverse = sort_by != "name"
        rows.sort(key=key, reverse=reverse)
        return rows[:limit]

    def kill_process(self, pid: int, force: bool = False) -> tuple[bool, str]:
        try:
            proc = psutil.Process(pid)
            name = proc.name()
            if force:
                proc.kill()
            else:
                proc.terminate()
            _gone, alive = psutil.wait_procs([proc], timeout=2)
            if alive:
                for p in alive:
                    p.kill()
                psutil.wait_procs(alive, timeout=2)
            return True, f"Ended process {name} (PID {pid})."
        except psutil.NoSuchProcess:
            return False, f"Process {pid} no longer exists."
        except psutil.AccessDenied:
            return False, f"Access denied ending PID {pid}. Try running the backend as Administrator."
        except Exception as exc:  # noqa: BLE001
            return False, f"Failed to end PID {pid}: {exc}"

    def _cpu(self) -> CpuMetrics:
        freq = None
        try:
            f = psutil.cpu_freq()
            freq = float(f.current) if f else None
        except Exception:
            freq = None

        load_avg = None
        try:
            load_avg = list(psutil.getloadavg())
        except (AttributeError, OSError):
            load_avg = None

        return CpuMetrics(
            percent=float(psutil.cpu_percent(interval=None)),
            per_core=[float(x) for x in psutil.cpu_percent(interval=None, percpu=True)],
            frequency_mhz=freq,
            count_logical=psutil.cpu_count(logical=True) or 1,
            count_physical=psutil.cpu_count(logical=False),
            load_avg=load_avg,
        )

    def _memory(self) -> MemoryMetrics:
        vm = psutil.virtual_memory()
        swap = psutil.swap_memory()
        return MemoryMetrics(
            total=int(vm.total),
            available=int(vm.available),
            used=int(vm.used),
            percent=float(vm.percent),
            swap_total=int(swap.total),
            swap_used=int(swap.used),
            swap_percent=float(swap.percent),
        )

    def _disks_cached(self, now: float) -> list[DiskPartition]:
        with self._cache_lock:
            if now - self._disk_cache_at < 8.0 and self._disk_cache:
                return list(self._disk_cache)
        disks = self._disks()
        with self._cache_lock:
            self._disk_cache = disks
            self._disk_cache_at = now
        return disks

    def _disks(self) -> list[DiskPartition]:
        result: list[DiskPartition] = []
        seen: set[str] = set()
        for part in psutil.disk_partitions(all=False):
            if not part.mountpoint or part.mountpoint in seen:
                continue
            if "cdrom" in (part.opts or "").lower():
                continue
            try:
                usage = psutil.disk_usage(part.mountpoint)
            except (PermissionError, OSError):
                continue
            seen.add(part.mountpoint)
            result.append(
                DiskPartition(
                    device=part.device,
                    mountpoint=part.mountpoint,
                    fstype=part.fstype or "unknown",
                    total=int(usage.total),
                    used=int(usage.used),
                    free=int(usage.free),
                    percent=float(usage.percent),
                )
            )
        return result

    def _disk_io(self, now: float) -> DiskIO | None:
        counters = psutil.disk_io_counters()
        if counters is None:
            return None

        read_bps = write_bps = 0.0
        if self._prev_disk and self._prev_time:
            dt = max(now - self._prev_time, 1e-6)
            read_bps = max(0.0, (counters.read_bytes - self._prev_disk.read_bytes) / dt)
            write_bps = max(0.0, (counters.write_bytes - self._prev_disk.write_bytes) / dt)

        self._prev_disk = counters
        return DiskIO(
            read_bytes=int(counters.read_bytes),
            write_bytes=int(counters.write_bytes),
            read_count=int(counters.read_count),
            write_count=int(counters.write_count),
            read_bytes_per_sec=read_bps,
            write_bytes_per_sec=write_bps,
        )

    def _network(self, now: float) -> NetworkIO:
        counters = psutil.net_io_counters()
        sent_bps = recv_bps = 0.0
        if self._prev_net and self._prev_time:
            dt = max(now - self._prev_time, 1e-6)
            sent_bps = max(0.0, (counters.bytes_sent - self._prev_net.bytes_sent) / dt)
            recv_bps = max(0.0, (counters.bytes_recv - self._prev_net.bytes_recv) / dt)
        self._prev_net = counters
        return NetworkIO(
            bytes_sent=int(counters.bytes_sent),
            bytes_recv=int(counters.bytes_recv),
            packets_sent=int(counters.packets_sent),
            packets_recv=int(counters.packets_recv),
            errin=int(counters.errin),
            errout=int(counters.errout),
            dropin=int(counters.dropin),
            dropout=int(counters.dropout),
            bytes_sent_per_sec=sent_bps,
            bytes_recv_per_sec=recv_bps,
        )

    def _interfaces_cached(self, now: float) -> list[NetworkInterface]:
        with self._cache_lock:
            if now - self._iface_cache_at < 10.0 and self._iface_cache:
                return list(self._iface_cache)
        rows = self._interfaces()
        with self._cache_lock:
            self._iface_cache = rows
            self._iface_cache_at = now
        return rows

    def _interfaces(self) -> list[NetworkInterface]:
        stats = psutil.net_if_stats()
        addrs = psutil.net_if_addrs()
        rows: list[NetworkInterface] = []
        for name, st in stats.items():
            addresses: list[str] = []
            for addr in addrs.get(name, []):
                family = getattr(addr.family, "name", str(addr.family))
                if family in ("AF_INET", "AF_INET6") or "AF_INET" in family:
                    addresses.append(addr.address)
            rows.append(
                NetworkInterface(
                    name=name,
                    is_up=bool(st.isup),
                    speed_mbps=int(st.speed) if st.speed and st.speed > 0 else None,
                    addresses=addresses,
                )
            )
        return rows

    def _battery(self) -> BatteryMetrics | None:
        try:
            bat = psutil.sensors_battery()
        except Exception:
            return None
        if bat is None:
            return None
        secs = None if bat.secsleft in (psutil.POWER_TIME_UNLIMITED, psutil.POWER_TIME_UNKNOWN) else int(bat.secsleft)
        return BatteryMetrics(
            percent=float(bat.percent),
            plugged_in=bool(bat.power_plugged),
            power_plugged=bool(bat.power_plugged),
            secs_left=secs,
        )


collector = MetricsCollector()
