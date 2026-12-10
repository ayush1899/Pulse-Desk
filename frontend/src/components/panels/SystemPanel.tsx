import type { Snapshot, SystemInfo } from '../../api/types'
import { formatPercent, formatUptime } from '../../utils/format'

type Props = {
  system: SystemInfo | null
  snapshot: Snapshot
}

export function SystemPanel({ system, snapshot }: Props) {
  if (!system) {
    return <div className="empty">Loading system details…</div>
  }

  const battery = snapshot.battery

  return (
    <div className="grid grid-2">
      <div className="panel">
        <div className="panel-head">
          <h2>Publisher</h2>
        </div>
        <div className="panel-body">
          <dl className="kv">
            <dt>Product</dt>
            <dd>PulseDesk</dd>
            <dt>Publisher</dt>
            <dd>{system.publisher || 'Jarvis Web Technologies'}</dd>
            <dt>Founder</dt>
            <dd>{system.founder || 'Ayush Ranjan Srivastava'}</dd>
            <dt>App version</dt>
            <dd>{system.app_version || '1.4.0'}</dd>
          </dl>
        </div>
      </div>

      <div className="panel">
        <div className="panel-head">
          <h2>Machine identity</h2>
        </div>
        <div className="panel-body">
          <dl className="kv">
            <dt>Hostname</dt>
            <dd>{system.hostname}</dd>
            <dt>Platform</dt>
            <dd>
              {system.platform} {system.platform_release}
            </dd>
            <dt>Version</dt>
            <dd>{system.platform_version}</dd>
            <dt>Architecture</dt>
            <dd>{system.architecture}</dd>
            <dt>Processor</dt>
            <dd>{system.processor || '—'}</dd>
            <dt>Uptime</dt>
            <dd>{formatUptime(system.uptime_seconds)}</dd>
            <dt>Boot time</dt>
            <dd>{new Date(system.boot_time * 1000).toLocaleString()}</dd>
            <dt>Users</dt>
            <dd>{system.users.length ? system.users.join(', ') : '—'}</dd>
            <dt>Runtime</dt>
            <dd>{system.python_version}</dd>
          </dl>
        </div>
      </div>

      <div className="panel">
        <div className="panel-head">
          <h2>Power & runtime</h2>
        </div>
        <div className="panel-body">
          <dl className="kv">
            <dt>Processes</dt>
            <dd>{snapshot.process_count}</dd>
            <dt>Health score</dt>
            <dd>{snapshot.health_score}/100</dd>
            <dt>Battery</dt>
            <dd>
              {battery?.percent != null
                ? `${formatPercent(battery.percent, 0)} · ${battery.power_plugged ? 'Plugged in' : 'On battery'}`
                : 'Desktop / not reported'}
            </dd>
            <dt>Time remaining</dt>
            <dd>
              {battery?.secs_left != null ? formatUptime(battery.secs_left) : '—'}
            </dd>
            <dt>Sample time</dt>
            <dd>{new Date(snapshot.timestamp * 1000).toLocaleString()}</dd>
          </dl>
        </div>
      </div>
    </div>
  )
}
