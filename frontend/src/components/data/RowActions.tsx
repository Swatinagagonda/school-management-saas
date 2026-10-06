import { MoreHorizontal } from 'lucide-react'
import { Menu, type MenuItem } from '@/components/ui/Menu'

/**
 * The actions button in a list's "Actions" column, and its menu.
 *
 * One small square icon button per row rather than a row of coloured ones,
 * the same on every list. It shows "Actions" as its tooltip, and its
 * accessible name adds whose row it is ("Actions for Asha Rao"), so it begins
 * with the column's heading and speech input can say "click Actions".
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
      triggerTitle="Actions"
      trigger={<MoreHorizontal className="size-4" aria-hidden="true" />}
      triggerClassName="inline-flex size-8 items-center justify-center rounded-lg border border-ink-200 bg-white text-ink-500 shadow-xs transition-colors hover:bg-ink-50 hover:text-ink-900 aria-expanded:bg-ink-50"
      items={items}
    />
  )
}
