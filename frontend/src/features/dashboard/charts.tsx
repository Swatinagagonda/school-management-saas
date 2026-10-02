import { cn } from '@/lib/cn'
import { formatMoney } from '@/features/finance/money'

/*
 * The dashboard's charts, drawn as plain SVG: two bar charts and a ring do not
 * justify a charting library in every visitor's download.
 *
 * Amounts arrive as strings to the paisa. They become numbers here only to
 * size a bar; every figure a person reads is the server's string, formatted.
 * Each chart carries the same figures as a table for screen readers.
 */

export interface BarSeries {
  key: string
  label: string
  /** A Tailwind fill class for the bar, and a bg class for its legend swatch. */
  fill: string
  swatch: string
}

export interface BarGroup {
  /** yyyy-MM */
  month: string
  values: Record<string, string>
}

/** Money as a plain number, to size a bar -- never displayed. */
function size(value: string | undefined): number {
  const n = Number(value ?? 0)
  return Number.isFinite(n) ? Math.max(n, 0) : 0
}

/** "Oct": three letters, which fit twelve to a phone's width. The year is in each bar's title and the table. */
function monthLabel(month: string): string {
  const [year, m] = month.split('-').map(Number)
  return new Date(year!, m! - 1, 1).toLocaleDateString('en-IN', { month: 'short' }).slice(0, 3)
}

function monthName(month: string): string {
  const [year, m] = month.split('-').map(Number)
  return new Date(year!, m! - 1, 1).toLocaleDateString('en-IN', { month: 'long', year: 'numeric' })
}

/**
 * Bars per month, either side by side (income against expenses) or stacked
 * (paid on unpaid). The tallest figure labels the scale, in the server's own
 * string, so even the axis is never a rounded float.
 */
export function MonthBars({
  title,
  groups,
  series,
  stacked = false,
}: {
  title: string
  groups: BarGroup[]
  series: BarSeries[]
  stacked?: boolean
}) {
  const height = 140
  const slot = 40
  const totalOf = (g: BarGroup) => series.reduce((sum, s) => sum + size(g.values[s.key]), 0)

  // The scale's top, and the server string that names it.
  let top = 0
  let topLabel: string | null = null
  for (const g of groups) {
    if (stacked) {
      const total = totalOf(g)
      if (total > top) {
        top = total
        topLabel = null
      }
    } else {
      for (const s of series) {
        if (size(g.values[s.key]) > top) {
          top = size(g.values[s.key])
          topLabel = g.values[s.key]!
        }
      }
    }
  }
  const empty = top === 0
  const scale = (v: number) => (empty ? 0 : (v / top) * height)

  return (
    <figure className="min-w-0">
      <figcaption className="sr-only">{title}</figcaption>
      <div className="mb-3 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-ink-600" aria-hidden="true">
        {series.map((s) => (
          <span key={s.key} className="inline-flex items-center gap-1.5">
            <span className={cn('size-2.5 rounded-xs', s.swatch)} />
            {s.label}
          </span>
        ))}
        {!empty && !stacked && topLabel && (
          <span className="ml-auto text-ink-400">Tallest bar {formatMoney(topLabel)}</span>
        )}
      </div>
      {empty ? (
        <p className="py-8 text-center text-sm text-ink-500">Nothing recorded in these twelve months yet.</p>
      ) : (
        <div aria-hidden="true">
          <svg
            viewBox={`0 0 ${groups.length * slot} ${height}`}
            preserveAspectRatio="none"
            className="h-36 w-full"
          >
            <line x1="0" x2={groups.length * slot} y1={height - 0.5} y2={height - 0.5} className="stroke-ink-200" />
            {groups.map((g, i) => {
              const x = i * slot
              if (stacked) {
                let y = height
                return (
                  <g key={g.month}>
                    {series.map((s) => {
                      const h = scale(size(g.values[s.key]))
                      y -= h
                      return h > 0 ? (
                        <rect key={s.key} x={x + 9} y={y} width={slot - 18} height={h} className={s.fill}>
                          <title>{`${monthName(g.month)} · ${s.label} ${formatMoney(g.values[s.key])}`}</title>
                        </rect>
                      ) : null
                    })}
                  </g>
                )
              }
              const width = (slot - 12) / series.length
              return (
                <g key={g.month}>
                  {series.map((s, j) => {
                    const h = scale(size(g.values[s.key]))
                    return h > 0 ? (
                      <rect key={s.key} x={x + 6 + j * width} y={height - h} width={width - 2} height={h} className={s.fill}>
                        <title>{`${monthName(g.month)} · ${s.label} ${formatMoney(g.values[s.key])}`}</title>
                      </rect>
                    ) : null
                  })}
                </g>
              )
            })}
          </svg>
          <div className="mt-1 grid text-center text-[10px] text-ink-500" style={{ gridTemplateColumns: `repeat(${groups.length}, minmax(0, 1fr))` }}>
            {groups.map((g) => (
              <span key={g.month}>{monthLabel(g.month)}</span>
            ))}
          </div>
        </div>
      )}
      <table className="sr-only">
        <caption>{title}</caption>
        <thead>
          <tr>
            <th scope="col">Month</th>
            {series.map((s) => (
              <th key={s.key} scope="col">
                {s.label}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {groups.map((g) => (
            <tr key={g.month}>
              <th scope="row">{monthName(g.month)}</th>
              {series.map((s) => (
                <td key={s.key}>{formatMoney(g.values[s.key])}</td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </figure>
  )
}

export interface RingPart {
  label: string
  value: number
  /** A Tailwind stroke class for the ring, and a bg class for the legend. */
  stroke: string
  swatch: string
}

/** A ring of counts with a legend: today's staff attendance. */
export function Ring({ title, parts, centre, centreLabel }: {
  title: string
  parts: RingPart[]
  centre: string
  centreLabel: string
}) {
  const total = parts.reduce((sum, p) => sum + p.value, 0)
  const radius = 40
  const circumference = 2 * Math.PI * radius
  let offset = 0

  return (
    <figure className="flex flex-col items-center gap-5 sm:flex-row sm:items-center">
      <figcaption className="sr-only">{title}</figcaption>
      <div className="relative size-32 shrink-0" aria-hidden="true">
        <svg viewBox="0 0 100 100" className="size-full -rotate-90">
          <circle cx="50" cy="50" r={radius} fill="none" strokeWidth="14" className="stroke-ink-100" />
          {total > 0 &&
            parts.map((p) => {
              if (p.value === 0) return null
              const length = (p.value / total) * circumference
              const arc = (
                <circle
                  key={p.label}
                  cx="50"
                  cy="50"
                  r={radius}
                  fill="none"
                  strokeWidth="14"
                  className={p.stroke}
                  strokeDasharray={`${length} ${circumference - length}`}
                  strokeDashoffset={-offset}
                />
              )
              offset += length
              return arc
            })}
        </svg>
        <div className="absolute inset-0 flex flex-col items-center justify-center">
          <span className="text-xl font-semibold text-ink-900 tabular">{centre}</span>
          <span className="text-[11px] text-ink-500">{centreLabel}</span>
        </div>
      </div>
      <ul className="grid w-full grid-cols-2 gap-x-4 gap-y-2 text-sm sm:grid-cols-1">
        {parts.map((p) => (
          <li key={p.label} className="flex items-center gap-2">
            <span className={cn('size-2.5 shrink-0 rounded-xs', p.swatch)} aria-hidden="true" />
            <span className="min-w-0 flex-1 truncate text-ink-600">{p.label}</span>
            <span className="font-medium text-ink-900 tabular">{p.value}</span>
          </li>
        ))}
      </ul>
    </figure>
  )
}
