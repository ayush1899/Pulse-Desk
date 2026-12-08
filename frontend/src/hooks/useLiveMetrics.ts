import { useEffect, useRef, useState } from 'react'
import { fetchHistory, fetchSnapshot, liveSocketUrl } from '../api/client'
import type { HistoryPoint, Snapshot } from '../api/types'

const MAX_POINTS = 120

export function useLiveMetrics() {
  const [snapshot, setSnapshot] = useState<Snapshot | null>(null)
  const [history, setHistory] = useState<HistoryPoint[]>([])
  const [connected, setConnected] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const retryRef = useRef(0)
  const wsRef = useRef<WebSocket | null>(null)

  useEffect(() => {
    let cancelled = false
    let pollTimer: number | undefined
    let reconnectTimer: number | undefined

    const pushHistory = (snap: Snapshot) => {
      setHistory((prev) => {
        const next: HistoryPoint = {
          timestamp: snap.timestamp,
          cpu_percent: snap.cpu.percent,
          memory_percent: snap.memory.percent,
          swap_percent: snap.memory.swap_percent,
          disk_read_bps: snap.disk_io?.read_bytes_per_sec ?? 0,
          disk_write_bps: snap.disk_io?.write_bytes_per_sec ?? 0,
          net_sent_bps: snap.network.bytes_sent_per_sec,
          net_recv_bps: snap.network.bytes_recv_per_sec,
        }
        const merged = [...prev, next]
        return merged.slice(-MAX_POINTS)
      })
    }

    const applySnapshot = (snap: Snapshot) => {
      setSnapshot(snap)
      pushHistory(snap)
      setError(null)
    }

    const startPolling = () => {
      const tick = async () => {
        try {
          const snap = await fetchSnapshot()
          if (!cancelled) applySnapshot(snap)
        } catch (err) {
          if (!cancelled) {
            setError(err instanceof Error ? err.message : 'Failed to fetch metrics')
            setConnected(false)
          }
        }
      }
      void tick()
      pollTimer = window.setInterval(tick, 2000)
    }

    const connectWs = () => {
      try {
        const ws = new WebSocket(liveSocketUrl())
        wsRef.current = ws

        ws.onopen = () => {
          if (cancelled) return
          setConnected(true)
          setError(null)
          retryRef.current = 0
          if (pollTimer) {
            window.clearInterval(pollTimer)
            pollTimer = undefined
          }
        }

        ws.onmessage = (event) => {
          try {
            const snap = JSON.parse(event.data as string) as Snapshot
            applySnapshot(snap)
          } catch {
            // ignore malformed frames
          }
        }

        ws.onerror = () => {
          setConnected(false)
        }

        ws.onclose = () => {
          if (cancelled) return
          setConnected(false)
          const delay = Math.min(8000, 800 * 2 ** retryRef.current)
          retryRef.current += 1
          reconnectTimer = window.setTimeout(() => {
            if (!pollTimer) startPolling()
            connectWs()
          }, delay)
        }
      } catch {
        startPolling()
      }
    }

    void (async () => {
      try {
        const [snap, hist] = await Promise.all([fetchSnapshot(), fetchHistory(MAX_POINTS)])
        if (cancelled) return
        setSnapshot(snap)
        setHistory(hist)
        setConnected(true)
      } catch (err) {
        if (!cancelled) {
          setError(err instanceof Error ? err.message : 'Backend unreachable')
        }
      }
      connectWs()
    })()

    return () => {
      cancelled = true
      if (pollTimer) window.clearInterval(pollTimer)
      if (reconnectTimer) window.clearTimeout(reconnectTimer)
      wsRef.current?.close()
    }
  }, [])

  return { snapshot, history, connected, error }
}
