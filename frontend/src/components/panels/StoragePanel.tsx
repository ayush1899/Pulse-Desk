import type { HistoryPoint, Snapshot } from '../../api/types'
import { formatBytes, formatPercent, formatRate } from '../../utils/format'
import { LiveAreaChart } from '../charts/LiveAreaChart'

type Props = {
  snapshot: Snapshot
  history: HistoryPoint[]
}

export function StoragePanel({ snapshot, history }: Props) {
  const io = snapshot.disk_io
  const chartData = history.map((h) => ({
    timestamp: h.timestamp,
    read: h.disk_read_bps,
    write: h.disk_write_bps,
  }))

  return (
    <div className="grid grid-2">
      <div className="panel">
        <div className="panel-head">
          <h2>Volumes</h2>
          <span className="hint">{snapshot.disks.length} mounts</span>
        </div>
        <div className="panel-body">
          {snapshot.disks.length === 0 ? (
            <div className="empty">No disk volumes reported.</div>
          ) : (
            snapshot.disks.map((disk) => (
              <div key={`${disk.device}-${disk.mountpoint}`} className="disk-row">
                <div className="row-top">
                  <div>
                    <strong>{disk.mountpoint}</strong>
                    <div className="muted" style={{ fontSize: '0.78rem' }}>
                      {disk.device} · {disk.fstype}
                    </div>
                  </div>
                  <div className="mono">{formatPercent(disk.percent, 1)}</div>
                </div>
                <div className={`meter ${disk.percent >= 90 ? 'danger' : disk.percent >= 80 ? 'warn' : ''}`}>
                  <span style={{ width: `${Math.min(100, disk.percent)}%` }} />
                </div>
                <div className="muted" style={{ fontSize: '0.78rem' }}>
                  {formatBytes(disk.used)} used · {formatBytes(disk.free)} free · {formatBytes(disk.total)} total
                </div>
              </div>
            ))
          )}
        </div>
      </div>

      <div className="panel">
        <div className="panel-head">
          <h2>Disk I/O throughput</h2>
          <span className="hint">
            R {formatRate(io?.read_bytes_per_sec ?? 0)} · W {formatRate(io?.write_bytes_per_sec ?? 0)}
          </span>
        </div>
        <div className="panel-body">
          <LiveAreaChart
            data={chartData}
            series={[
              { key: 'read', label: 'Read B/s', color: '#2dd4bf' },
              { key: 'write', label: 'Write B/s', color: '#fb7185' },
            ]}
            yDomain={['auto', 'auto']}
            yFormatter={(v) => formatBytes(v, 0)}
            heightClass="lg"
          />
          {io ? (
            <div className="grid grid-2" style={{ marginTop: '0.85rem' }}>
              <div>
                <div className="muted">Total read</div>
                <div className="mono">{formatBytes(io.read_bytes)}</div>
              </div>
              <div>
                <div className="muted">Total write</div>
                <div className="mono">{formatBytes(io.write_bytes)}</div>
              </div>
            </div>
          ) : null}
        </div>
      </div>
    </div>
  )
}
