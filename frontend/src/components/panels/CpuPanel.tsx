import type { HistoryPoint, Snapshot } from '../../api/types'
import { formatPercent } from '../../utils/format'
import { LiveAreaChart } from '../charts/LiveAreaChart'

type Props = {
  snapshot: Snapshot
  history: HistoryPoint[]
}

export function CpuPanel({ snapshot, history }: Props) {
  const chartData = history.map((h) => ({
    timestamp: h.timestamp,
    cpu: h.cpu_percent,
  }))

  return (
    <div className="grid grid-2">
      <div className="panel">
        <div className="panel-head">
          <h2>CPU utilization</h2>
          <span className="hint mono">{formatPercent(snapshot.cpu.percent, 1)}</span>
        </div>
        <div className="panel-body">
          <LiveAreaChart
            data={chartData}
            series={[{ key: 'cpu', label: 'CPU %', color: '#2dd4bf' }]}
            heightClass="lg"
          />
          <div className="grid grid-2" style={{ marginTop: '1rem' }}>
            <div>
              <div className="muted">Logical / physical</div>
              <div className="mono">
                {snapshot.cpu.count_logical} / {snapshot.cpu.count_physical ?? '—'}
              </div>
            </div>
            <div>
              <div className="muted">Frequency</div>
              <div className="mono">
                {snapshot.cpu.frequency_mhz != null
                  ? `${snapshot.cpu.frequency_mhz.toFixed(0)} MHz`
                  : '—'}
              </div>
            </div>
          </div>
        </div>
      </div>

      <div className="panel">
        <div className="panel-head">
          <h2>Per-core load</h2>
          <span className="hint">{snapshot.cpu.per_core.length} cores</span>
        </div>
        <div className="panel-body">
          <div className="core-grid">
            {snapshot.cpu.per_core.map((value, index) => (
              <div key={index} className="core-cell">
                <div className="label">CORE {index}</div>
                <div className="val">{formatPercent(value, 0)}</div>
                <div className={`meter ${value >= 90 ? 'danger' : value >= 75 ? 'warn' : ''}`}>
                  <span style={{ width: `${Math.min(100, value)}%` }} />
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  )
}
