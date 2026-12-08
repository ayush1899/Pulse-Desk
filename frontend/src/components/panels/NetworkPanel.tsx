import type { HistoryPoint, Snapshot } from '../../api/types'
import { formatBytes, formatRate } from '../../utils/format'
import { LiveAreaChart } from '../charts/LiveAreaChart'
import { StatTile } from '../ui/StatTile'

type Props = {
  snapshot: Snapshot
  history: HistoryPoint[]
}

export function NetworkPanel({ snapshot, history }: Props) {
  const n = snapshot.network
  const chartData = history.map((h) => ({
    timestamp: h.timestamp,
    recv: h.net_recv_bps,
    sent: h.net_sent_bps,
  }))

  return (
    <div className="grid" style={{ gap: '1rem' }}>
      <div className="grid grid-4">
        <StatTile label="Download" value={formatRate(n.bytes_recv_per_sec)} sub="live receive rate" />
        <StatTile label="Upload" value={formatRate(n.bytes_sent_per_sec)} sub="live send rate" />
        <StatTile
          label="Total received"
          value={formatBytes(n.bytes_recv)}
          sub={`${n.packets_recv.toLocaleString()} packets`}
        />
        <StatTile
          label="Errors / drops"
          value={`${n.errin + n.errout}`}
          sub={`${n.dropin + n.dropout} dropped`}
        />
      </div>

      <div className="grid grid-2">
        <div className="panel">
          <div className="panel-head">
            <h2>Throughput</h2>
            <span className="hint">bytes / second</span>
          </div>
          <div className="panel-body">
            <LiveAreaChart
              data={chartData}
              series={[
                { key: 'recv', label: 'Download', color: '#38bdf8' },
                { key: 'sent', label: 'Upload', color: '#2dd4bf' },
              ]}
              yDomain={['auto', 'auto']}
              yFormatter={(v) => formatBytes(v, 0)}
              heightClass="lg"
            />
          </div>
        </div>

        <div className="panel">
          <div className="panel-head">
            <h2>Interfaces</h2>
            <span className="hint">{snapshot.interfaces.length}</span>
          </div>
          <div className="panel-body">
            {snapshot.interfaces.map((iface) => (
              <div key={iface.name} className="net-row">
                <div className="row-top">
                  <strong>{iface.name}</strong>
                  <span className="mono" style={{ color: iface.is_up ? '#34d399' : '#fb7185' }}>
                    {iface.is_up ? 'UP' : 'DOWN'}
                  </span>
                </div>
                <div className="muted" style={{ fontSize: '0.78rem' }}>
                  {iface.speed_mbps ? `${iface.speed_mbps} Mbps · ` : ''}
                  {iface.addresses.length ? iface.addresses.join(', ') : 'No IP'}
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  )
}
