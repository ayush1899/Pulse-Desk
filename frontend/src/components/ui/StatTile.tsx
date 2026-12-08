import type { ReactNode } from 'react'
import { clsx, formatPercent } from '../../utils/format'

type Props = {
  label: string
  value: string
  sub?: string
  percent?: number
  icon?: ReactNode
}

function tone(percent?: number) {
  if (percent == null) return ''
  if (percent >= 90) return 'danger'
  if (percent >= 75) return 'warn'
  return ''
}

export function StatTile({ label, value, sub, percent, icon }: Props) {
  return (
    <div className="stat-tile">
      <div className="stat-label">
        <span>{label}</span>
        {icon}
      </div>
      <div className="stat-value">{value}</div>
      {sub ? <div className="stat-sub">{sub}</div> : null}
      {percent != null ? (
        <>
          <div className={clsx('meter', tone(percent))}>
            <span style={{ width: `${Math.min(100, Math.max(0, percent))}%` }} />
          </div>
          <div className="stat-sub mono">{formatPercent(percent, 1)} utilized</div>
        </>
      ) : null}
    </div>
  )
}
