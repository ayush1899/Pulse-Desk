import { useCallback, useEffect, useState } from 'react'
import { fetchProcesses, killProcess } from '../api/client'
import type { ProcessInfo } from '../api/types'

export function useProcesses(enabled: boolean) {
  const [processes, setProcesses] = useState<ProcessInfo[]>([])
  const [sortBy, setSortBy] = useState<'cpu' | 'memory' | 'name' | 'pid'>('cpu')
  const [loading, setLoading] = useState(false)
  const [message, setMessage] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  const refresh = useCallback(async () => {
    setLoading(true)
    try {
      const rows = await fetchProcesses(60, sortBy)
      setProcesses(rows)
      setError(null)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load processes')
    } finally {
      setLoading(false)
    }
  }, [sortBy])

  useEffect(() => {
    if (!enabled) return
    void refresh()
    const id = window.setInterval(() => void refresh(), 3000)
    return () => window.clearInterval(id)
  }, [enabled, refresh])

  const endProcess = useCallback(
    async (pid: number, force = false) => {
      try {
        const result = await killProcess(pid, force)
        setMessage(result.message)
        await refresh()
        return result
      } catch (err) {
        const text = err instanceof Error ? err.message : 'Failed to end process'
        setError(text)
        return { success: false, message: text }
      }
    },
    [refresh],
  )

  return {
    processes,
    sortBy,
    setSortBy,
    loading,
    message,
    setMessage,
    error,
    refresh,
    endProcess,
  }
}
