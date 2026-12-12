import { ChevronDown } from 'lucide-react'
import { useEffect, useId, useRef, useState } from 'react'
import { cn } from '@/lib/cn'

/** Ten base colours, each with lighter and darker shades: the palette of a word processor's colour button. */
const BASES = ['#000000', '#7A1F2B', '#B91C1C', '#EA580C', '#F2B705', '#15803D', '#0F766E', '#0D2B54', '#1D4ED8', '#6D28D9']
const GREYS = ['#FFFFFF', '#F3F4F6', '#D1D5DB', '#9CA3AF', '#4B5563']

function mix(hex: string, toward: number, by: number) {
  const n = parseInt(hex.slice(1), 16)
  const ch = [(n >> 16) & 255, (n >> 8) & 255, n & 255].map((c) => Math.round(c + (toward - c) * by))
  return `#${ch.map((c) => c.toString(16).padStart(2, '0')).join('').toUpperCase()}`
}

/** Rows: the base colours, three lighter, one darker; a row of greys first. */
const PALETTE: string[][] = [
  [...GREYS, '#374151', '#1F2937', '#111827', '#0B0F19', '#000000'],
  BASES,
  BASES.map((c) => mix(c, 255, 0.8)),
  BASES.map((c) => mix(c, 255, 0.6)),
  BASES.map((c) => mix(c, 255, 0.35)),
  BASES.map((c) => mix(c, 0, 0.35)),
]

/** Colours that go together, set at once (main and second colour). */
export type ColourPair = { name: string; main: string; second: string }

/**
 * A colour button with a drop-down palette, as in a word processor (owner, 2026-12-12: "keep color option more"):
 * sixty colours in shades, the card's colour pairs when given, and More colours for any colour at all.
 */
export function ColourMenu({ label, value, onChange, pairs, onPair, disabled = false }: {
  label: string
  value: string
  onChange: (hex: string) => void
  /** Ready pairs of main and second colour, shown above the palette. */
  pairs?: ColourPair[]
  onPair?: (pair: ColourPair) => void
  disabled?: boolean
}) {
  const [open, setOpen] = useState(false)
  const box = useRef<HTMLDivElement>(null)
  const id = useId()
  useEffect(() => {
    if (!open) return
    const away = (e: MouseEvent) => { if (box.current && !box.current.contains(e.target as Node)) setOpen(false) }
    const esc = (e: KeyboardEvent) => { if (e.key === 'Escape') setOpen(false) }
    document.addEventListener('mousedown', away)
    document.addEventListener('keydown', esc)
    return () => { document.removeEventListener('mousedown', away); document.removeEventListener('keydown', esc) }
  }, [open])
  const pick = (hex: string) => { onChange(hex); setOpen(false) }
  const now = value.toUpperCase()
  return (
    <div ref={box} className="relative">
      <button type="button" disabled={disabled} aria-haspopup="dialog" aria-expanded={open} aria-controls={id}
        aria-label={`${label}: ${now}`} onClick={() => setOpen((o) => !o)}
        className="flex h-8 items-center gap-2 rounded-lg border border-ink-200 bg-white px-2 text-sm hover:bg-ink-50 disabled:opacity-50">
        <span className="size-4 rounded border border-ink-300" style={{ backgroundColor: value }} data-fixed-colors />
        <span className="whitespace-nowrap">{label}</span>
        <ChevronDown className="size-3.5 text-ink-500" aria-hidden="true" />
      </button>
      {open && (
        <div id={id} role="dialog" aria-label={`${label} colours`}
          className="absolute left-0 top-full z-30 mt-1 w-64 space-y-2 rounded-xl border border-ink-200 bg-white p-3 shadow-lg">
          {pairs && onPair && (
            <div>
              <p className="mb-1 text-[11px] font-semibold uppercase tracking-wide text-ink-500">Colour pairs</p>
              <div className="grid grid-cols-4 gap-1.5">
                {pairs.map((p) => (
                  <button key={p.name} type="button" title={p.name} aria-label={`Colour pair ${p.name}`}
                    onClick={() => { onPair(p); setOpen(false) }} data-fixed-colors
                    className="flex h-6 overflow-hidden rounded border border-ink-200 hover:ring-2 hover:ring-brand-400">
                    <span className="flex-[2]" style={{ backgroundColor: p.main }} />
                    <span className="flex-1" style={{ backgroundColor: p.second }} />
                  </button>
                ))}
              </div>
            </div>
          )}
          <div>
            <p className="mb-1 text-[11px] font-semibold uppercase tracking-wide text-ink-500">Colours</p>
            <div role="radiogroup" aria-label={label} className="grid grid-cols-10 gap-1">
              {PALETTE.flat().map((c, i) => (
                <button key={`${c}-${i}`} type="button" role="radio" aria-checked={now === c} aria-label={`${label} ${c}`} title={c}
                  onClick={() => pick(c)} data-fixed-colors
                  className={cn('size-5 rounded-sm border border-ink-200', now === c && 'ring-2 ring-brand-500 ring-offset-1')}
                  style={{ backgroundColor: c }} />
              ))}
            </div>
          </div>
          <label className="flex items-center justify-between gap-2 border-t border-ink-100 pt-2 text-sm text-ink-800">
            More colours…
            <input type="color" value={value} aria-label={`${label}: more colours`}
              onChange={(e) => onChange(e.target.value.toUpperCase())}
              className="h-7 w-10 cursor-pointer rounded border border-ink-200" />
          </label>
        </div>
      )}
    </div>
  )
}
