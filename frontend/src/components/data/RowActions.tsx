import { ChevronDown } from 'lucide-react'
import { Menu, type MenuItem } from '@/components/ui/Menu'

/**
 * The "Actions" button at the end of a list row, and its menu.
 *
 * One quiet outlined button per row rather than a row of coloured ones, and
 * the same label on every list. The visible word is "Actions"; the accessible
 * name adds whose row it is ("Actions for Asha Rao"), which still begins with
 * what is on screen, so speech input can say "click Actions".
 *
 * The menu floats on the page, because list tables scroll inside their own
 * box and would otherwise clip it.
 */
export function RowActions({ name, items }: {
  /** Whose row this is, for the accessible name: "Asha Rao". */
  name: string
  items: MenuItem[]
}) {
  return (
    <Menu
      label={`Actions for ${name}`}
      floating
      trigger={
        <>
          Actions
          <ChevronDown className="size-3.5 text-ink-400" aria-hidden="true" />
        </>
      }
      triggerClassName="inline-flex h-8 items-center gap-1 whitespace-nowrap rounded-lg border border-ink-200 bg-white px-2.5 text-xs font-medium text-ink-700 shadow-xs transition-colors hover:bg-ink-50 hover:text-ink-900 aria-expanded:bg-ink-50"
      items={items}
    />
  )
}
