import type {
  ActionResult,
  HistoryPoint,
  ProcessInfo,
  Snapshot,
  SystemInfo,
} from './types'

async function getJson<T>(url: string): Promise<T> {
  const res = await fetch(url)
  if (!res.ok) {
    throw new Error(`Request failed: ${res.status} ${res.statusText}`)
  }
  return res.json() as Promise<T>
}

export function fetchSnapshot(): Promise<Snapshot> {
  return getJson('/api/snapshot')
}

export function fetchHistory(limit = 120): Promise<HistoryPoint[]> {
  return getJson(`/api/history?limit=${limit}`)
}

export function fetchSystem(): Promise<SystemInfo> {
  return getJson('/api/system')
}

export function fetchProcesses(
  limit = 50,
  sortBy: 'cpu' | 'memory' | 'name' | 'pid' = 'cpu',
): Promise<ProcessInfo[]> {
  return getJson(`/api/processes?limit=${limit}&sort_by=${sortBy}`)
}

export async function killProcess(pid: number, force = false): Promise<ActionResult> {
  const res = await fetch('/api/processes/kill', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ pid, force }),
  })
  if (!res.ok) {
    throw new Error(`Kill failed: ${res.status}`)
  }
  return res.json() as Promise<ActionResult>
}

export function liveSocketUrl(): string {
  const protocol = window.location.protocol === 'https:' ? 'wss' : 'ws'
  const host = window.location.host
  return `${protocol}://${host}/api/ws/live`
}
