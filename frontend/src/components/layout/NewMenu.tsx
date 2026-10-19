import { Plus } from 'lucide-react'
import { Menu, type MenuItem } from '@/components/ui/Menu'
import { useAuth } from '@/features/auth/AuthProvider'
import { visibleShortcuts } from './shortcuts'

/**
 * "+ New" in the top bar: the same shortcuts the dashboard offers, reachable
 * from every page.
 *
 * The point is that starting a job never requires going home first. The
 * creating actions come first and the places to go follow, because someone
 * who opened this menu almost always wants the former.
 *
 * Nothing is shown that the person cannot use, so the menu never leads to a
 * 403. Rendered as nothing at all when they can use none of it, rather than
 * as an empty button.
 */
export function NewMenu() {
  const { can } = useAuth()
  const shortcuts = visibleShortcuts(can)
  if (shortcuts.length === 0) return null

  const creating = shortcuts.filter((s) => s.creates)
  const going = shortcuts.filter((s) => !s.creates)

  const items: MenuItem[] = [
    ...creating.map((s): MenuItem => ({
      kind: 'link',
      label: s.label,
      to: s.to,
      icon: <s.icon className="size-4" aria-hidden="true" />,
    })),
    ...(creating.length > 0 && going.length > 0 ? [{ kind: 'separator' } as MenuItem] : []),
    ...going.map((s): MenuItem => ({
      kind: 'link',
      label: s.label,
      to: s.to,
      icon: <s.icon className="size-4" aria-hidden="true" />,
    })),
  ]

  return (
    <Menu
      label="New"
      triggerTitle="Start something new"
      triggerClassName="inline-flex h-9 items-center gap-1.5 rounded-lg bg-brand-600 pl-2.5 pr-3 text-sm font-medium text-white shadow-xs transition-colors hover:bg-brand-700"
      trigger={
        <>
          <Plus className="size-4" aria-hidden="true" />
          <span className="hidden sm:inline">New</span>
        </>
      }
      items={items}
    />
  )
}
