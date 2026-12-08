import { Cpu, HardDrive, MemoryStick, Network } from 'lucide-react'
import type { HistoryPoint, Snapshot } from '../../api/types'
import { formatBytes, formatPercent, formatRate } from '../../utils/format'
import { LiveAreaChart } from '../charts/LiveAreaChart'
import { HealthScore } from '../ui/HealthScore'
import { StatTile } from '../ui/StatTile'

type Props = {
  snapshot: Snapshot
  history: HistoryPoint[]
}

export function OverviewPanel({ snapshot, history }: Props) {
  const disk = snapshot.disks[0]
  const chartData = history.map((h) => ({
    timestamp: h.timestamp,
    cpu: h.cpu_percent,
    memory: h.memory_percent,
  }))

  const critical = snapshot.insights.filter((i) => i.severity === 'critical' || i.severity === 'warning')

  return (
    <div className="grid" style={{ gap: '1rem' }}>
      <div className="grid grid-4">
        <StatTile
          label="CPU"
          value={formatPercent(snapshot.cpu.percent, 1)}
          sub={`${snapshot.cpu.count_logical} logical cores`}
          percent={snapshot.cpu.percent}
          icon={<Cpu size={16} />}
        />
        <StatTile
          label="Memory"
          value={formatPercent(snapshot.memory.percent, 1)}
          sub={`${formatBytes(snapshot.memory.used)} / ${formatBytes(snapshot.memory.total)}`}
          percent={snapshot.memory.percent}
          icon={<MemoryStick size={16} />}
        />
        <StatTile
          label="Primary Disk"
          value={disk ? formatPercent(disk.percent, 1) : '—'}
          sub={disk ? `${disk.mountpoint} · ${formatBytes(disk.free)} free` : 'No volume'}
          percent={disk?.percent}
          icon={<HardDrive size={16} />}
        />
        <StatTile
          label="Network"
          value={formatRate(snapshot.network.bytes_recv_per_sec)}
          sub={`↑ ${formatRate(snapshot.network.bytes_sent_per_sec)} · ${snapshot.process_count} processes`}
          icon={<Network size={16} />}
        />
      </div>

      <div className="grid grid-3">
        <div className="panel">
          <div className="panel-head">
            <h2>Health score</h2>
            <span className="hint">live</span>
          </div>
          <div className="panel-body">
            <HealthScore score={snapshot.health_score} />
            <p className="muted" style={{ textAlign: 'center', margin: 0, fontSize: '0.84rem' }}>
              Weighted from CPU, RAM, storage, swap, battery, and process pressure.
            </p>
          </div>
        </div>

        <div className="panel span-2">
          <div className="panel-head">
            <h2>CPU & memory trend</h2>
            <span className="hint">last ~{history.length} samples</span>
          </div>
          <div className="panel-body">
            <LiveAreaChart
              data={chartData}
              series={[
                { key: 'cpu', label: 'CPU %', color: '#2dd4bf' },
                { key: 'memory', label: 'Memory %', color: '#38bdf8' },
              ]}
            />
          </div>
        </div>
      </div>

      <div className="panel">
        <div className="panel-head">
          <h2>Priority concerns</h2>
          <span className="hint">{critical.length} actionable</span>
        </div>
        <div className="panel-body">
          {critical.length === 0 ? (
            <div className="empty">No warnings right now. System looks stable.</div>
          ) : (
            critical.slice(0, 4).map((item) => (
              <div key={item.id} className={`insight ${item.severity}`}>
                <div className="insight-icon">{item.severity === 'critical' ? '!' : 'i'}</div>
                <div>
                  <h4>{item.title}</h4>
                  <p>{item.description}</p>
                  <div className="fix">
                    <strong>Fix: </strong>
                    {item.recommendation}
                  </div>
                </div>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  )
}
