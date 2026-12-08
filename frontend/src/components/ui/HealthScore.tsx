import { healthLabel, healthTone } from '../../utils/format'

type Props = {
  score: number
}

export function HealthScore({ score }: Props) {
  const radius = 54
  const circumference = 2 * Math.PI * radius
  const offset = circumference - (Math.min(100, Math.max(0, score)) / 100) * circumference
  const tone = healthTone(score)
  const stroke = tone === 'good' ? '#34d399' : tone === 'warn' ? '#f5b942' : '#fb7185'

  return (
    <div className="score-ring" aria-label={`Health score ${score}`}>
      <svg viewBox="0 0 128 128">
        <circle className="track" cx="64" cy="64" r={radius} />
        <circle
          className="value"
          cx="64"
          cy="64"
          r={radius}
          stroke={stroke}
          strokeDasharray={circumference}
          strokeDashoffset={offset}
        />
      </svg>
      <div className="score-center">
        <strong>{score}</strong>
        <span>{healthLabel(score)}</span>
      </div>
    </div>
  )
}
