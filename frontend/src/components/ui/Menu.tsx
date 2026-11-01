import { Check } from 'lucide-react'
import { useEffect, useId, useLayoutEffect, useRef, useState, type CSSProperties, type ReactNode } from 'react'
import { createPortal } from 'react-dom'
import { Link } from 'react-router-dom'
import { cn } from '@/lib/cn'

export type MenuItem =
  | { kind: 'link'; label: string; to: string; icon?: ReactNode }
  | { kind: 'button'; label: string; onSelect: () => void; icon?: ReactNode; tone?: 'default' | 'danger' }
  | { kind: 'separator' }
  /** A small heading over the items after it, e.g. "Appearance". Not focusable. */
  | { kind: 'heading'; label: string }
  /** One of a set of choices, with a tick on the chosen one. Choosing keeps the menu open, so the change can be seen. */
  | { kind: 'choice'; label: string; checked: boolean; onSelect: () => void; icon?: ReactNode }

interface MenuProps {
  /** The trigger's accessible name. */
  label: string
  trigger: ReactNode
  items: MenuItem[]
  /** Content above the items, e.g. who is signed in. */
  header?: ReactNode
  align?: 'left' | 'right'
  triggerClassName?: string
  /** A tooltip for the trigger, e.g. when it is an icon alone. */
  triggerTitle?: string
  /**
   * Open as a layer on the page itself, beside the trigger, instead of
   * inside the trigger's box. For a menu inside a container that scrolls or
   * clips, such as a row of a table: it would otherwise be cut off. Rendered
   * at the end of the body, because a container-query box (as the tables
   * are) becomes the frame even for fixed positioning. Opens upwards when
   * there is no room below.
   */
  floating?: boolean
}

/**
 * A small dropdown menu (the account menu).
 *
 * Menu-button pattern: the trigger announces `aria-haspopup` and
 * `aria-expanded`; opening moves focus to the first item; arrow keys move
 * between items, Escape closes and returns focus to the trigger, and a click
 * outside closes it.
 */
/** The menu's width (w-64), for placing a floating one. */
const MENU_WIDTH = 256

export function Menu({ label, trigger, items, header, align = 'right', triggerClassName, triggerTitle, floating = false }: MenuProps) {
  const [open, setOpen] = useState(false)
  const [position, setPosition] = useState<CSSProperties | null>(null)
  const rootRef = useRef<HTMLDivElement>(null)
  const triggerRef = useRef<HTMLButtonElement>(null)
  const menuRef = useRef<HTMLDivElement>(null)
  const menuId = useId()

  const focusables = () =>
    Array.from(menuRef.current?.querySelectorAll<HTMLElement>('[role="menuitem"], [role="menuitemradio"]') ?? [])

  // Opening moves focus to the first item, once it can take focus: a floating menu stays hidden until it
  // has been placed, and a hidden item cannot be focused (owner, 2026-11-01: Enter left focus on the trigger).
  const focusedOnOpen = useRef(false)
  useEffect(() => {
    if (!open) {
      focusedOnOpen.current = false
      return
    }
    if (focusedOnOpen.current || (floating && !position)) return
    focusedOnOpen.current = true
    focusables()[0]?.focus()
  }, [open, floating, position])

  useEffect(() => {
    if (!open) return

    function onPointerDown(event: PointerEvent) {
      const target = event.target as Node
      if (!rootRef.current?.contains(target) && !menuRef.current?.contains(target)) setOpen(false)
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

  // Placed before paint, so the layer never flashes in the wrong spot.
  useLayoutEffect(() => {
    if (!open || !floating || !triggerRef.current) {
      setPosition(null)
      return
    }
    const trigger = triggerRef.current
    const height = 16 + items.length * 40
    // Follows the trigger as the page scrolls (a smooth scroll can still be
    // moving when the menu opens); closes once the trigger has left the screen.
    function place() {
      const rect = trigger.getBoundingClientRect()
      if (rect.bottom < 0 || rect.top > window.innerHeight) {
        setOpen(false)
        return
      }
      const below = window.innerHeight - rect.bottom > height + 8
      // Lined up with the trigger's right edge, unless that would run off the
      // left of the screen (a trigger near the left): then its left edge.
      const fitsLeftwards = rect.right - MENU_WIDTH >= 8
      setPosition({
        position: 'fixed',
        ...(fitsLeftwards
          ? { right: Math.max(window.innerWidth - rect.right, 8) }
          : { left: Math.max(Math.min(rect.left, window.innerWidth - MENU_WIDTH - 8), 8) }),
        ...(below ? { top: rect.bottom + 6 } : { bottom: window.innerHeight - rect.top + 6 }),
      })
    }
    place()
    window.addEventListener('scroll', place, true)
    window.addEventListener('resize', place)
    return () => {
      window.removeEventListener('scroll', place, true)
      window.removeEventListener('resize', place)
    }
  }, [open, floating, items.length])

  const itemClass =
    'flex w-full items-center gap-2.5 rounded-lg px-2.5 py-2 text-left text-sm transition-colors ' +
    'focus:outline-none focus-visible:outline-none focus:bg-ink-100'

  const menu = (
    <div
      ref={menuRef}
      id={menuId}
      role="menu"
      aria-label={label}
      style={floating ? (position ?? { position: 'fixed', visibility: 'hidden' }) : undefined}
      className={cn(
        'z-50 w-64 rounded-xl border border-ink-200/80 bg-white p-1.5 shadow-overlay animate-pop-in',
        !floating && 'absolute top-full mt-2 origin-top',
        !floating && (align === 'right' ? 'right-0' : 'left-0'),
      )}
    >
      {header && <div className="border-b border-ink-100 px-2.5 pb-2.5 pt-1.5 mb-1">{header}</div>}
      {items.map((item, index) =>
        item.kind === 'separator' ? (
          <div key={`sep-${index}`} role="separator" className="my-1 h-px bg-ink-100" />
        ) : item.kind === 'heading' ? (
          <p key={`heading-${item.label}`} role="presentation" className="px-2.5 pb-1 pt-1.5 text-xs font-semibold uppercase tracking-wider text-ink-600">
            {item.label}
          </p>
        ) : item.kind === 'choice' ? (
          <button
            key={item.label}
            type="button"
            role="menuitemradio"
            aria-checked={item.checked}
            onClick={item.onSelect}
            className={cn(itemClass, item.checked ? 'font-medium text-ink-900' : 'text-ink-700', 'hover:bg-ink-100')}
          >
            <span className="text-ink-400">{item.icon}</span>
            <span className="flex-1">{item.label}</span>
            {item.checked && <Check className="size-4 text-brand-600" aria-hidden="true" />}
          </button>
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
  )

  return (
    <div ref={rootRef} className="relative">
      <button
        ref={triggerRef}
        type="button"
        aria-label={label}
        title={triggerTitle}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls={open ? menuId : undefined}
        onClick={() => setOpen((value) => !value)}
        className={triggerClassName}
      >
        {trigger}
      </button>

      {open && (floating ? createPortal(menu, document.body) : menu)}
    </div>
  )
}
