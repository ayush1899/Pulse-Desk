import { AlertTriangle, CheckCircle2, Info, Siren } from 'lucide-react'
import type { HealthInsight, Snapshot } from '../../api/types'
import { HealthScore } from '../ui/HealthScore'

type Props = {
  snapshot: Snapshot
}

function iconFor(severity: HealthInsight['severity']) {
  if (severity === 'critical') return <Siren size={18} />
  if (severity === 'warning') return <AlertTriangle size={18} />
  if (severity === 'good') return <CheckCircle2 size={18} />
  return <Info size={18} />
}

export function InsightsPanel({ snapshot }: Props) {
  const actionable = snapshot.insights.filter((i) => i.severity !== 'good')
  const healthy = snapshot.insights.filter((i) => i.severity === 'good')

  return (
    <div className="grid grid-3">
      <div className="panel">
        <div className="panel-head">
          <h2>Health posture</h2>
        </div>
        <div className="panel-body">
          <HealthScore score={snapshot.health_score} />
          <p className="muted" style={{ textAlign: 'center', fontSize: '0.84rem' }}>
            {actionable.length
              ? `${actionable.length} issue${actionable.length === 1 ? '' : 's'} need attention.`
              : 'No active concerns. Keep monitoring during heavy workloads.'}
          </p>
        </div>
      </div>

      <div className="panel span-2">
        <div className="panel-head">
          <h2>Recommended fixes</h2>
          <span className="hint">prioritized</span>
        </div>
        <div className="panel-body">
          {actionable.length === 0 ? (
            <div className="empty">Everything looks healthy. Suggestions will appear when metrics drift.</div>
          ) : (
            actionable.map((item) => (
              <div key={item.id} className={`insight ${item.severity}`}>
                <div className="insight-icon">{iconFor(item.severity)}</div>
                <div>
                  <div className="muted" style={{ fontSize: '0.72rem', marginBottom: 4 }}>
                    {item.category}
                    {item.metric_value != null
                      ? ` · ${item.metric_value.toFixed(1)}${item.metric_label ? ` ${item.metric_label}` : ''}`
                      : ''}
                  </div>
                  <h4>{item.title}</h4>
                  <p>{item.description}</p>
                  <div className="fix">
                    <strong>What to do: </strong>
                    {item.recommendation}
                  </div>
                </div>
              </div>
            ))
          )}

          {healthy.length > 0 ? (
            <div style={{ marginTop: '1rem' }}>
              <h3 style={{ margin: '0 0 0.65rem', fontSize: '0.9rem', color: '#8eacb5' }}>Healthy signals</h3>
              {healthy.map((item) => (
                <div key={item.id} className={`insight ${item.severity}`}>
                  <div className="insight-icon">{iconFor(item.severity)}</div>
                  <div>
                    <h4>{item.title}</h4>
                    <p>{item.description}</p>
                  </div>
                </div>
              ))}
            </div>
          ) : null}
        </div>
      </div>
    </div>
  )
}
