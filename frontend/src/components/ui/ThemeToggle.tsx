import { Monitor, Moon, Sun } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { LABEL, NEXT, useTheme, type ThemeChoice } from '@/lib/theme'

const ICON: Record<ThemeChoice, typeof Sun> = { light: Sun, dark: Moon, system: Monitor }

/**
 * Light, dark, or the device's own setting: one round button that moves to
 * the next each time it is pressed. Its name says the current choice and
 * what pressing will do; after a press a short note shows, and is announced,
 * which mode is now on.
 *
 * `tone="onDark"` for dark bars (the portal's header): a light icon.
 */
export function ThemeToggle({ tone = 'onLight', className = '' }: { tone?: 'onLight' | 'onDark'; className?: string }) {
  const { choice, cycle } = useTheme()
  const [note, setNote] = useState<string | null>(null)
  const timer = useRef<number | undefined>(undefined)
  useEffect(() => () => window.clearTimeout(timer.current), [])

  const Icon = ICON[choice]
  const look = tone === 'onDark'
    ? 'text-white hover:bg-white/15'
    : 'text-ink-700 hover:bg-ink-100 hover:text-ink-950'

  return (
    // Positioned by the caller when it passes its own (absolute ...), else relative,
    // so the note below always has something to sit under.
    <span className={`inline-flex ${/\b(absolute|fixed|sticky)\b/.test(className) ? '' : 'relative'} ${className}`}>
      <button
        type="button"
        onClick={() => {
          cycle()
          setNote(`${LABEL[NEXT[choice]]}${NEXT[choice] === 'system' ? '' : ' mode'}`)
          window.clearTimeout(timer.current)
          timer.current = window.setTimeout(() => setNote(null), 1600)
        }}
        aria-label={`Theme: ${LABEL[choice]}. Switch to ${LABEL[NEXT[choice]]}`}
        title={`Theme: ${LABEL[choice]}. Switch to ${LABEL[NEXT[choice]]}`}
        data-testid="theme-toggle"
        data-choice={choice}
        className={`inline-flex size-11 items-center justify-center rounded-full transition-colors ${look}`}
      >
        <Icon className="size-5" aria-hidden="true" />
      </button>
      {/* Announced to screen readers; shown briefly to everyone else. */}
      <span role="status" className="sr-only">{note ? `${note} on` : ''}</span>
      {note && (
        <span aria-hidden="true" className="pointer-events-none absolute right-0 top-full z-50 mt-1 whitespace-nowrap rounded-md bg-ink-900 px-2 py-1 text-xs font-medium text-ink-50 shadow-lg motion-safe:animate-fade-in">
          {note}
        </span>
      )}
    </span>
  )
}
