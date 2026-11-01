import { Monitor, Moon, Sun } from 'lucide-react'
import { Menu } from '@/components/ui/Menu'
import { cn } from '@/lib/cn'
import { LABEL, useTheme, type ThemeChoice } from '@/lib/theme'

const ICON: Record<ThemeChoice, typeof Sun> = { light: Sun, dark: Moon, system: Monitor }
const CHOICES: ThemeChoice[] = ['light', 'dark', 'system']

/**
 * The office's theme button (owner, 2026-11-01): a round sun / moon / screen
 * icon for the current choice, opening a small menu of Light, Dark and Match
 * device with the current one ticked. The menu pattern gives the keyboard and
 * screen readers what they need (arrow keys, Enter or Space, Escape back to the
 * button; each choice read out as checked or not). The choice is remembered on
 * this device, and every theme control on the page follows it.
 *
 * `tone="onDark"` in the dark menu drawer. The menu floats, so near the bottom
 * of the screen it opens upwards.
 */
export function ThemeMenu({ tone = 'onLight' }: { tone?: 'onLight' | 'onDark' }) {
  const { choice, choose } = useTheme()
  const Icon = ICON[choice]
  return (
    <span data-testid="theme-menu" data-choice={choice} className="inline-flex">
      <Menu
        label={`Theme: ${LABEL[choice]}`}
        triggerTitle={`Theme: ${LABEL[choice]}`}
        floating
        trigger={<Icon className="size-5" aria-hidden="true" />}
        triggerClassName={cn(
          'inline-flex size-11 items-center justify-center rounded-full transition-colors',
          tone === 'onDark' ? 'text-white hover:bg-white/15' : 'text-ink-700 hover:bg-ink-100 hover:text-ink-950',
        )}
        items={[
          { kind: 'heading', label: 'Theme' },
          ...CHOICES.map((value) => {
            const ChoiceIcon = ICON[value]
            return {
              kind: 'choice' as const,
              label: LABEL[value],
              checked: choice === value,
              onSelect: () => choose(value),
              icon: <ChoiceIcon className="size-4" />,
            }
          }),
        ]}
      />
    </span>
  )
}
