import {
  Area,
  AreaChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { formatTime } from '../../utils/format'

type Series = {
  key: string
  label: string
  color: string
}

type Point = Record<string, number | string>

type Props = {
  data: Point[]
  series: Series[]
  yDomain?: [number, number] | ['auto', 'auto']
  yFormatter?: (v: number) => string
  heightClass?: string
}

export function LiveAreaChart({
  data,
  series,
  yDomain = [0, 100],
  yFormatter = (v) => `${v}`,
  heightClass = '',
}: Props) {
  return (
    <div className={`chart-wrap ${heightClass}`.trim()}>
      <ResponsiveContainer width="100%" height="100%">
        <AreaChart data={data} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
          <defs>
            {series.map((s) => (
              <linearGradient key={s.key} id={`grad-${s.key}`} x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stopColor={s.color} stopOpacity={0.35} />
                <stop offset="100%" stopColor={s.color} stopOpacity={0.02} />
              </linearGradient>
            ))}
          </defs>
          <CartesianGrid stroke="rgba(148,196,206,0.08)" vertical={false} />
          <XAxis
            dataKey="timestamp"
            tickFormatter={(v) => formatTime(Number(v))}
            stroke="#62808a"
            tick={{ fill: '#8eacb5', fontSize: 11 }}
            minTickGap={40}
          />
          <YAxis
            domain={yDomain}
            tickFormatter={(v) => yFormatter(Number(v))}
            stroke="#62808a"
            tick={{ fill: '#8eacb5', fontSize: 11 }}
            width={54}
          />
          <Tooltip
            contentStyle={{
              background: '#0c1a1f',
              border: '1px solid rgba(148,196,206,0.2)',
              borderRadius: 12,
              fontFamily: 'IBM Plex Mono, monospace',
              fontSize: 12,
            }}
            labelFormatter={(v) => formatTime(Number(v))}
            formatter={(value, name) => {
              const seriesItem = series.find((s) => s.key === name)
              return [yFormatter(Number(value ?? 0)), seriesItem?.label ?? String(name)]
            }}
          />
          <Legend
            wrapperStyle={{ fontSize: 12, color: '#8eacb5' }}
            formatter={(value) => series.find((s) => s.key === value)?.label ?? value}
          />
          {series.map((s) => (
            <Area
              key={s.key}
              type="monotone"
              dataKey={s.key}
              name={s.key}
              stroke={s.color}
              fill={`url(#grad-${s.key})`}
              strokeWidth={2}
              isAnimationActive={false}
              dot={false}
            />
          ))}
        </AreaChart>
      </ResponsiveContainer>
    </div>
  )
}
