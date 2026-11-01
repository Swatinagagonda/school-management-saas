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
          <span className="ml-auto text-ink-500">Tallest bar {formatMoney(topLabel)}</span>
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
      {/* For screen readers. In an sr-only box, not sr-only itself: a table ignores the 1px width and
          stretched the page 17px past a 360px phone. */}
      <div className="sr-only">
      <table>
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
      </div>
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

/**
 * A ring of counts with a legend: a part-to-whole at a glance.
 *
 * Deliberately a ring, and only for three to six parts that sum to a
 * meaningful whole. Two parts are a ratio, which a Progress meter states
 * better -- which is why the fee split on the dashboard stays a meter rather
 * than becoming a two-slice pie.
 *
 * Each slice is parted from the next by a hairline of the surface, so
 * neighbouring colours never touch. Where two hues sit close together under
 * colour-blindness, that gap and the named, counted legend carry the
 * difference instead of the hue alone.
 */
export function Ring({ title, parts, centre, centreLabel, hideZeroParts = false }: {
  title: string
  parts: RingPart[]
  centre: string
  centreLabel: string
  /**
   * Leave out parts that are zero.
   *
   * For a register with six possible statuses, five rows reading "0 · 0%"
   * are noise that push the chart off a laptop screen. The ring itself is
   * unaffected -- a zero draws no arc either way -- and the full list is on
   * the register the card links to.
   */
  hideZeroParts?: boolean
}) {
  const total = parts.reduce((sum, p) => sum + p.value, 0)
  // Never hide everything: an all-zero register still has to say so.
  const shown = hideZeroParts && total > 0 ? parts.filter((p) => p.value > 0) : parts
  const radius = 40
  const circumference = 2 * Math.PI * radius
  /** A hairline of surface between slices, dropped when a slice cannot spare it. */
  const GAP = 2
  let offset = 0

  return (
    // Named explicitly: a figcaption alone does not reliably name a figure for
    // assistive technology, and this page now carries more than one ring.
    // A container query, not a viewport one: this ring sits in a wide column on
    // one dashboard and a narrow side column on another, and the viewport says
    // nothing about which. Measured against the viewport, the legend went
    // side-by-side in a 290px column and truncated "Not marked" to "Not m...".
    <figure aria-label={title} className="@container">
      <figcaption className="sr-only">{title}</figcaption>
      {/* Side by side from 288px of container: stacked, this card was taller
          than half a laptop screen on its own. */}
      <div className="flex flex-col items-center gap-4 @2xs:flex-row @2xs:items-center">
      <div className="relative size-20 shrink-0" aria-hidden="true">
        <svg viewBox="0 0 100 100" className="size-full -rotate-90">
          <circle cx="50" cy="50" r={radius} fill="none" strokeWidth="14" className="stroke-ink-100" />
          {total > 0 &&
            parts.map((p) => {
              if (p.value === 0) return null
              const length = (p.value / total) * circumference
              // A single slice filling the ring has no neighbour to be parted from.
              const drawn = length >= GAP * 2 && p.value < total ? length - GAP : length
              const arc = (
                <circle
                  key={p.label}
                  cx="50"
                  cy="50"
                  r={radius}
                  fill="none"
                  strokeWidth="14"
                  className={p.stroke}
                  strokeDasharray={`${drawn} ${circumference - drawn}`}
                  strokeDashoffset={-offset}
                >
                  <title>{`${p.label}: ${p.value} of ${total}`}</title>
                </circle>
              )
              offset += length
              return arc
            })}
        </svg>
        <div className="absolute inset-0 flex flex-col items-center justify-center">
          <span className="text-lg font-semibold leading-tight text-ink-900 tabular">{centre}</span>
          <span className="text-[10px] leading-tight text-ink-500">{centreLabel}</span>
        </div>
      </div>
        {/* One column, always. Two columns saved a little height and cost the
            ends of the longest labels -- "Not marked" became "Not m...". Six
            rows is not enough height to be worth a word nobody can read. */}
        <ul className="grid w-full gap-y-1 text-xs">
        {shown.map((p) => (
          <li key={p.label} className="flex items-center gap-2">
            <span className={cn('size-2 shrink-0 rounded-xs', p.swatch)} aria-hidden="true" />
            <span className="min-w-0 flex-1 text-ink-600">{p.label}</span>
            <span className="font-medium text-ink-900 tabular">{p.value}</span>
            {total > 0 && (
              <span className="w-9 shrink-0 text-right text-[11px] text-ink-500 tabular">
                {Math.round((p.value / total) * 100)}%
              </span>
            )}
          </li>
        ))}
        </ul>
      </div>
    </figure>
  )
}
