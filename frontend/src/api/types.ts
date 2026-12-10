export type Severity = 'critical' | 'warning' | 'info' | 'good'

export interface CpuMetrics {
  percent: number
  per_core: number[]
  frequency_mhz: number | null
  count_logical: number
  count_physical: number | null
  load_avg: number[] | null
}

export interface MemoryMetrics {
  total: number
  available: number
  used: number
  percent: number
  swap_total: number
  swap_used: number
  swap_percent: number
}

export interface DiskPartition {
  device: string
  mountpoint: string
  fstype: string
  total: number
  used: number
  free: number
  percent: number
}

export interface DiskIO {
  read_bytes: number
  write_bytes: number
  read_count: number
  write_count: number
  read_bytes_per_sec: number
  write_bytes_per_sec: number
}

export interface NetworkIO {
  bytes_sent: number
  bytes_recv: number
  packets_sent: number
  packets_recv: number
  errin: number
  errout: number
  dropin: number
  dropout: number
  bytes_sent_per_sec: number
  bytes_recv_per_sec: number
}

export interface NetworkInterface {
  name: string
  is_up: boolean
  speed_mbps: number | null
  addresses: string[]
}

export interface BatteryMetrics {
  percent: number | null
  plugged_in: boolean | null
  secs_left: number | null
  power_plugged: boolean | null
}

export interface HealthInsight {
  id: string
  severity: Severity
  category: string
  title: string
  description: string
  recommendation: string
  metric_value: number | null
  metric_label: string | null
}

export interface Snapshot {
  timestamp: number
  cpu: CpuMetrics
  memory: MemoryMetrics
  disks: DiskPartition[]
  disk_io: DiskIO | null
  network: NetworkIO
  interfaces: NetworkInterface[]
  battery: BatteryMetrics | null
  process_count: number
  health_score: number
  insights: HealthInsight[]
}

export interface HistoryPoint {
  timestamp: number
  cpu_percent: number
  memory_percent: number
  swap_percent: number
  disk_read_bps: number
  disk_write_bps: number
  net_sent_bps: number
  net_recv_bps: number
}

export interface ProcessInfo {
  pid: number
  name: string
  username: string | null
  status: string
  cpu_percent: number
  memory_percent: number
  memory_rss: number
  create_time: number | null
  num_threads: number | null
  cmdline: string | null
}

export interface SystemInfo {
  hostname: string
  platform: string
  platform_release: string
  platform_version: string
  architecture: string
  processor: string
  boot_time: number
  uptime_seconds: number
  python_version: string
  users: string[]
  publisher?: string
  founder?: string
  app_version?: string
}

export interface ActionResult {
  success: boolean
  message: string
  details?: Record<string, unknown> | null
}

export type ViewId =
  | 'overview'
  | 'cpu'
  | 'memory'
  | 'storage'
  | 'network'
  | 'processes'
  | 'insights'
  | 'system'
