import { RefreshCw } from 'lucide-react'
import type { ProcessInfo } from '../../api/types'
import { formatBytes, formatPercent } from '../../utils/format'

type Props = {
  processes: ProcessInfo[]
  sortBy: 'cpu' | 'memory' | 'name' | 'pid'
  setSortBy: (v: 'cpu' | 'memory' | 'name' | 'pid') => void
  loading: boolean
  message: string | null
  error: string | null
  onRefresh: () => void
  onKill: (pid: number, force?: boolean) => Promise<unknown>
}

export function ProcessesPanel({
  processes,
  sortBy,
  setSortBy,
  loading,
  message,
  error,
  onRefresh,
  onKill,
}: Props) {
  return (
    <div className="panel">
      <div className="panel-head">
        <div>
          <h2>Running processes</h2>
          <div className="hint" style={{ marginTop: 4 }}>
            Stop closes an app's background work. If it is on screen, Android asks you to confirm Force stop.
          </div>
        </div>
        <div className="panel-tools">
          <div className="segmented" role="group" aria-label="Sort processes">
            {(['cpu', 'memory', 'name', 'pid'] as const).map((key) => (
              <button
                key={key}
                type="button"
                className={sortBy === key ? 'active' : ''}
                onClick={() => setSortBy(key)}
              >
                {key}
              </button>
            ))}
          </div>
          <button type="button" className="btn" onClick={onRefresh} disabled={loading}>
            <RefreshCw size={14} style={{ marginRight: 6, verticalAlign: -2 }} />
            Refresh
          </button>
        </div>
      </div>
      <div className="panel-body">
        {message ? <div className="toast">{message}</div> : null}
        {error ? <div className="error-banner">{error}</div> : null}
        <div className="table-wrap">
          <table className="data">
            <thead>
              <tr>
                <th>PID</th>
                <th>Name</th>
                <th>User</th>
                <th>CPU</th>
                <th>Memory</th>
                <th>RSS</th>
                <th>Status</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              {processes.map((proc) => (
                <tr key={proc.pid}>
                  <td className="mono" data-label="PID">{proc.pid}</td>
                  <td data-label="Name" title={proc.cmdline ?? proc.name}>{proc.name}</td>
                  <td data-label="User">{proc.username ?? '—'}</td>
                  <td className="mono" data-label="CPU">{formatPercent(proc.cpu_percent, 1)}</td>
                  <td className="mono" data-label="Memory">{formatPercent(proc.memory_percent, 1)}</td>
                  <td className="mono" data-label="RSS">{formatBytes(proc.memory_rss)}</td>
                  <td data-label="Status">{proc.status}</td>
                  <td data-label="Action">
                    <button
                      type="button"
                      className="btn danger"
                      onClick={() => {
                        const ok = window.confirm(
                          `Stop "${proc.name}"?\n\nBackground work closes immediately. If the app is open, confirm Force stop on the next screen.`,
                        )
                        if (!ok) return
                        void onKill(proc.pid, true)
                      }}
                    >
                      Stop
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  )
}
