import { useEffect, useMemo, useState } from 'react'
import { fetchSystem } from './api/client'
import type { SystemInfo, ViewId } from './api/types'
import { Sidebar } from './components/Sidebar'
import { CpuPanel } from './components/panels/CpuPanel'
import { InsightsPanel } from './components/panels/InsightsPanel'
import { MemoryPanel } from './components/panels/MemoryPanel'
import { NetworkPanel } from './components/panels/NetworkPanel'
import { OverviewPanel } from './components/panels/OverviewPanel'
import { ProcessesPanel } from './components/panels/ProcessesPanel'
import { StoragePanel } from './components/panels/StoragePanel'
import { SystemPanel } from './components/panels/SystemPanel'
import { useLiveMetrics } from './hooks/useLiveMetrics'
import { useProcesses } from './hooks/useProcesses'
import { formatUptime, healthLabel } from './utils/format'

const titles: Record<ViewId, { title: string; blurb: string }> = {
  overview: {
    title: 'System overview',
    blurb: 'Live vitals, score, trends, and the highest-priority fixes in one place.',
  },
  cpu: {
    title: 'CPU monitor',
    blurb: 'Utilization history and per-core pressure for spotting saturation early.',
  },
  memory: {
    title: 'Memory monitor',
    blurb: 'RAM and swap pressure with live trendlines to catch thrashing before it hurts.',
  },
  storage: {
    title: 'Storage monitor',
    blurb: 'Volume capacity and disk throughput so low space or I/O storms are obvious.',
  },
  network: {
    title: 'Network monitor',
    blurb: 'Live bandwidth, cumulative traffic, and interface status.',
  },
  processes: {
    title: 'Process explorer',
    blurb: 'Recent apps on this phone. Stop closes background work, or opens Force stop when the app is on screen.',
  },
  insights: {
    title: 'Insights & fixes',
    blurb: 'Actionable recommendations generated from live health signals.',
  },
  system: {
    title: 'System details',
    blurb: 'Host identity, uptime, power state, and runtime metadata.',
  },
}

export default function App() {
  const [view, setView] = useState<ViewId>('overview')
  const [system, setSystem] = useState<SystemInfo | null>(null)
  const { snapshot, history, connected, error } = useLiveMetrics()
  const processes = useProcesses(view === 'processes')

  useEffect(() => {
    void fetchSystem()
      .then(setSystem)
      .catch(() => setSystem(null))
  }, [])

  const meta = titles[view]

  const chips = useMemo(() => {
    if (!snapshot) return []
    return [
      `Score ${snapshot.health_score} · ${healthLabel(snapshot.health_score)}`,
      system ? `Up ${formatUptime(system.uptime_seconds)}` : null,
      `${snapshot.process_count} processes`,
      connected ? 'Live' : 'Polling',
    ].filter(Boolean) as string[]
  }, [snapshot, system, connected])

  return (
    <div className="app-shell">
      <Sidebar
        view={view}
        onChange={setView}
        connected={connected}
        hostname={system?.hostname}
      />
      <main className="main">
        <header className="topbar">
          <div>
            <h1>{meta.title}</h1>
            <p>{meta.blurb}</p>
          </div>
          <div className="top-meta">
            {chips.map((chip) => (
              <span key={chip} className="chip">
                {chip}
              </span>
            ))}
          </div>
        </header>

        {error ? (
          <div className="error-banner">
            Backend connection issue: {error}. Start the Python API on port 8000, then refresh.
          </div>
        ) : null}

        {!snapshot ? (
          <div className="panel">
            <div className="panel-body">
              <div className="empty">Connecting to live metrics…</div>
            </div>
          </div>
        ) : (
          <>
            {view === 'overview' && <OverviewPanel snapshot={snapshot} history={history} />}
            {view === 'cpu' && <CpuPanel snapshot={snapshot} history={history} />}
            {view === 'memory' && <MemoryPanel snapshot={snapshot} history={history} />}
            {view === 'storage' && <StoragePanel snapshot={snapshot} history={history} />}
            {view === 'network' && <NetworkPanel snapshot={snapshot} history={history} />}
            {view === 'processes' && (
              <ProcessesPanel
                processes={processes.processes}
                sortBy={processes.sortBy}
                setSortBy={processes.setSortBy}
                loading={processes.loading}
                message={processes.message}
                error={processes.error}
                onRefresh={() => void processes.refresh()}
                onKill={processes.endProcess}
              />
            )}
            {view === 'insights' && <InsightsPanel snapshot={snapshot} />}
            {view === 'system' && <SystemPanel system={system} snapshot={snapshot} />}
          </>
        )}
      </main>
    </div>
  )
}
