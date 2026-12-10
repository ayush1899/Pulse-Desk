import type { ReactNode } from 'react'
import {
  Activity,
  Cpu,
  HardDrive,
  Info,
  MemoryStick,
  Network,
  Radar,
  ListTree,
  Sparkles,
} from 'lucide-react'
import type { ViewId } from '../api/types'
import { clsx } from '../utils/format'

type Props = {
  view: ViewId
  onChange: (view: ViewId) => void
  connected: boolean
  hostname?: string
}

const items: Array<{ id: ViewId; label: string; short: string; icon: ReactNode }> = [
  { id: 'overview', label: 'Overview', short: 'Home', icon: <Radar size={18} /> },
  { id: 'cpu', label: 'CPU', short: 'CPU', icon: <Cpu size={18} /> },
  { id: 'memory', label: 'Memory', short: 'RAM', icon: <MemoryStick size={18} /> },
  { id: 'storage', label: 'Storage', short: 'Disk', icon: <HardDrive size={18} /> },
  { id: 'network', label: 'Network', short: 'Net', icon: <Network size={18} /> },
  { id: 'processes', label: 'Processes', short: 'Apps', icon: <ListTree size={18} /> },
  { id: 'insights', label: 'Insights & Fixes', short: 'Fixes', icon: <Sparkles size={18} /> },
  { id: 'system', label: 'System', short: 'Info', icon: <Info size={18} /> },
]

export function Sidebar({ view, onChange, connected, hostname }: Props) {
  return (
    <aside className="sidebar">
      <div className="brand">
        <div className="brand-mark" aria-hidden>
          <Activity size={22} />
        </div>
        <div className="brand-copy">
          <div className="brand-name">PulseDesk</div>
          <div className="brand-sub">Jarvis Web Technologies</div>
        </div>
      </div>

      <nav className="nav" aria-label="Primary">
        {items.map((item) => (
          <button
            key={item.id}
            type="button"
            className={clsx('nav-btn', view === item.id && 'active')}
            onClick={() => onChange(item.id)}
          >
            {item.icon}
            <span className="nav-label">{item.label}</span>
            <span className="nav-short">{item.short}</span>
          </button>
        ))}
      </nav>

      <div className="sidebar-foot">
        <div className="live-pill">
          <span className={clsx('live-dot', connected && 'on')} />
          {connected ? 'Live stream' : 'Reconnecting…'}
        </div>
        <div className="muted" style={{ fontSize: '0.75rem' }}>
          {hostname ?? 'Local host'}
        </div>
      </div>
    </aside>
  )
}
