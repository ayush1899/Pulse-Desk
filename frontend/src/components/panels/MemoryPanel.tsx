import type { HistoryPoint, Snapshot } from '../../api/types'
import { formatBytes, formatPercent } from '../../utils/format'
import { LiveAreaChart } from '../charts/LiveAreaChart'
import { StatTile } from '../ui/StatTile'

type Props = {
  snapshot: Snapshot
  history: HistoryPoint[]
}

export function MemoryPanel({ snapshot, history }: Props) {
  const m = snapshot.memory
  const chartData = history.map((h) => ({
    timestamp: h.timestamp,
    memory: h.memory_percent,
    swap: h.swap_percent,
  }))

  return (
    <div className="grid" style={{ gap: '1rem' }}>
      <div className="grid grid-4">
        <StatTile
          label="RAM used"
          value={formatBytes(m.used)}
          sub={`of ${formatBytes(m.total)}`}
          percent={m.percent}
        />
        <StatTile label="Available" value={formatBytes(m.available)} sub="ready for apps" />
        <StatTile
          label="Swap used"
          value={m.swap_total ? formatBytes(m.swap_used) : 'None'}
          sub={m.swap_total ? `of ${formatBytes(m.swap_total)}` : 'No page file detected'}
          percent={m.swap_total ? m.swap_percent : undefined}
        />
        <StatTile
          label="Pressure"
          value={formatPercent(m.percent, 1)}
          sub={m.percent >= 85 ? 'Consider freeing memory' : 'Within healthy range'}
        />
      </div>

      <div className="panel">
        <div className="panel-head">
          <h2>Memory & swap trend</h2>
          <span className="hint">percent over time</span>
        </div>
        <div className="panel-body">
          <LiveAreaChart
            data={chartData}
            series={[
              { key: 'memory', label: 'RAM %', color: '#38bdf8' },
              { key: 'swap', label: 'Swap %', color: '#f5b942' },
            ]}
            heightClass="lg"
          />
        </div>
      </div>
    </div>
  )
}
