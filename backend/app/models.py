from __future__ import annotations

from typing import Any, Literal

from pydantic import BaseModel, Field


class CpuMetrics(BaseModel):
    percent: float
    per_core: list[float]
    frequency_mhz: float | None = None
    count_logical: int
    count_physical: int | None = None
    load_avg: list[float] | None = None


class MemoryMetrics(BaseModel):
    total: int
    available: int
    used: int
    percent: float
    swap_total: int
    swap_used: int
    swap_percent: float


class DiskPartition(BaseModel):
    device: str
    mountpoint: str
    fstype: str
    total: int
    used: int
    free: int
    percent: float


class DiskIO(BaseModel):
    read_bytes: int
    write_bytes: int
    read_count: int
    write_count: int
    read_bytes_per_sec: float = 0
    write_bytes_per_sec: float = 0


class NetworkIO(BaseModel):
    bytes_sent: int
    bytes_recv: int
    packets_sent: int
    packets_recv: int
    errin: int
    errout: int
    dropin: int
    dropout: int
    bytes_sent_per_sec: float = 0
    bytes_recv_per_sec: float = 0


class NetworkInterface(BaseModel):
    name: str
    is_up: bool
    speed_mbps: int | None = None
    addresses: list[str] = Field(default_factory=list)


class BatteryMetrics(BaseModel):
    percent: float | None = None
    plugged_in: bool | None = None
    secs_left: int | None = None
    power_plugged: bool | None = None


class ProcessInfo(BaseModel):
    pid: int
    name: str
    username: str | None = None
    status: str
    cpu_percent: float
    memory_percent: float
    memory_rss: int
    create_time: float | None = None
    num_threads: int | None = None
    cmdline: str | None = None


class SystemInfo(BaseModel):
    hostname: str
    platform: str
    platform_release: str
    platform_version: str
    architecture: str
    processor: str
    boot_time: float
    uptime_seconds: float
    python_version: str
    users: list[str] = Field(default_factory=list)


class HealthInsight(BaseModel):
    id: str
    severity: Literal["critical", "warning", "info", "good"]
    category: str
    title: str
    description: str
    recommendation: str
    metric_value: float | None = None
    metric_label: str | None = None


class Snapshot(BaseModel):
    timestamp: float
    cpu: CpuMetrics
    memory: MemoryMetrics
    disks: list[DiskPartition]
    disk_io: DiskIO | None = None
    network: NetworkIO
    interfaces: list[NetworkInterface] = Field(default_factory=list)
    battery: BatteryMetrics | None = None
    process_count: int
    health_score: int
    insights: list[HealthInsight] = Field(default_factory=list)


class HistoryPoint(BaseModel):
    timestamp: float
    cpu_percent: float
    memory_percent: float
    swap_percent: float
    disk_read_bps: float
    disk_write_bps: float
    net_sent_bps: float
    net_recv_bps: float


class KillProcessRequest(BaseModel):
    pid: int
    force: bool = False


class ActionResult(BaseModel):
    success: bool
    message: str
    details: dict[str, Any] | None = None
