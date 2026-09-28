import { useEffect, useId, useRef, useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { cn } from '@/lib/cn'

export type MenuItem =
  | { kind: 'link'; label: string; to: string; icon?: ReactNode }
  | { kind: 'button'; label: string; onSelect: () => void; icon?: ReactNode; tone?: 'default' | 'danger' }
  | { kind: 'separator' }

interface MenuProps {
  /** The trigger's accessible name. */
  label: string
  trigger: ReactNode
  items: MenuItem[]
  /** Content above the items, e.g. who is signed in. */
  header?: ReactNode
  align?: 'left' | 'right'
  triggerClassName?: string
}

/**
 * A small dropdown menu (the account menu).
 *
 * Menu-button pattern: the trigger announces `aria-haspopup` and
 * `aria-expanded`; opening moves focus to the first item; arrow keys move
 * between items, Escape closes and returns focus to the trigger, and a click
 * outside closes it.
 */
export function Menu({ label, trigger, items, header, align = 'right', triggerClassName }: MenuProps) {
  const [open, setOpen] = useState(false)
  const rootRef = useRef<HTMLDivElement>(null)
  const triggerRef = useRef<HTMLButtonElement>(null)
  const menuId = useId()

  const focusables = () =>
    Array.from(rootRef.current?.querySelectorAll<HTMLElement>('[role="menuitem"]') ?? [])

  useEffect(() => {
    if (!open) return
    focusables()[0]?.focus()

    function onPointerDown(event: PointerEvent) {
      if (!rootRef.current?.contains(event.target as Node)) setOpen(false)
    }
    function onKeyDown(event: KeyboardEvent) {
      const list = focusables()
      const index = list.indexOf(document.activeElement as HTMLElement)
      if (event.key === 'Escape') {
        event.preventDefault()
        setOpen(false)
        triggerRef.current?.focus()
      } else if (event.key === 'ArrowDown') {
        event.preventDefault()
        list[(index + 1) % list.length]?.focus()
      } else if (event.key === 'ArrowUp') {
        event.preventDefault()
        list[(index - 1 + list.length) % list.length]?.focus()
      } else if (event.key === 'Tab') {
        setOpen(false)
      }
    }
    document.addEventListener('pointerdown', onPointerDown)
    document.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('pointerdown', onPointerDown)
      document.removeEventListener('keydown', onKeyDown)
    }
  }, [open])

  const itemClass =
    'flex w-full items-center gap-2.5 rounded-lg px-2.5 py-2 text-left text-sm transition-colors ' +
    'focus:outline-none focus-visible:outline-none focus:bg-ink-100'

  return (
    <div ref={rootRef} className="relative">
      <button
        ref={triggerRef}
        type="button"
        aria-label={label}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls={open ? menuId : undefined}
        onClick={() => setOpen((value) => !value)}
        className={triggerClassName}
      >
        {trigger}
      </button>

      {open && (
        <div
          id={menuId}
          role="menu"
          aria-label={label}
          className={cn(
            'absolute top-full z-50 mt-2 w-64 origin-top rounded-xl border border-ink-200/80 bg-white p-1.5 shadow-overlay animate-pop-in',
            align === 'right' ? 'right-0' : 'left-0',
          )}
        >
          {header && <div className="border-b border-ink-100 px-2.5 pb-2.5 pt-1.5 mb-1">{header}</div>}
          {items.map((item, index) =>
            item.kind === 'separator' ? (
              <div key={`sep-${index}`} role="separator" className="my-1 h-px bg-ink-100" />
            ) : item.kind === 'link' ? (
              <Link
                key={item.label}
                to={item.to}
                role="menuitem"
                onClick={() => setOpen(false)}
                className={cn(itemClass, 'text-ink-700 hover:bg-ink-100')}
              >
                <span className="text-ink-400">{item.icon}</span>
                {item.label}
              </Link>
            ) : (
              <button
                key={item.label}
                type="button"
                role="menuitem"
                onClick={() => {
                  setOpen(false)
                  item.onSelect()
                }}
                className={cn(
                  itemClass,
                  item.tone === 'danger' ? 'text-danger-700 hover:bg-danger-50 focus:bg-danger-50' : 'text-ink-700 hover:bg-ink-100',
                )}
              >
                <span className={item.tone === 'danger' ? 'text-danger-500' : 'text-ink-400'}>{item.icon}</span>
                {item.label}
              </button>
            ),
          )}
        </div>
      )}
    </div>
  )
}
