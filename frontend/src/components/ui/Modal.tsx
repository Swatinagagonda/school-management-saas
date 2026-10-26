import { X } from 'lucide-react'
import { useEffect, useId, useRef, type ReactNode } from 'react'
import { createPortal } from 'react-dom'
import { cn } from '@/lib/cn'

interface ModalProps {
  open: boolean
  onClose: () => void
  title: string
  description?: string
  children?: ReactNode
  footer?: ReactNode
  /** Wider dialogs for forms; the default suits a question. */
  size?: 'sm' | 'md'
}

/**
 * The dialog every modal surface in the app is built from.
 *
 * Written once because the accessible parts of a dialog are the parts that get
 * skipped: a hand-rolled overlay usually has the backdrop and the close button
 * and none of the rest.
 *
 * What it does that a `<div className="fixed inset-0">` does not:
 *
 * - **Moves focus in, and puts it back.** Opening a dialog without moving
 *   focus leaves a keyboard user tabbing through the page behind it. Closing
 *   without restoring focus drops them at the top of the document, having lost
 *   the button they were on.
 * - **Traps Tab.** Focus that leaves a modal is focus in content the dialog
 *   claims is inert.
 * - **Escape closes**, which is expected of anything modal.
 * - **Locks body scroll**, so the page behind does not scroll under the
 *   overlay on a phone.
 * - **Announces itself**: `role="dialog"`, `aria-modal`, and the title wired
 *   up through `aria-labelledby` so a screen reader says what opened.
 *
 * Rendered through a portal so no ancestor's `overflow` or stacking context
 * can clip it.
 */
export function Modal({
  open,
  onClose,
  title,
  description,
  children,
  footer,
  size = 'sm',
}: ModalProps) {
  const panelRef = useRef<HTMLDivElement>(null)
  const restoreFocusRef = useRef<HTMLElement | null>(null)
  const titleId = useId()
  const descriptionId = useId()

  // Remember what had focus, move it into the dialog, and put it back on close.
  useEffect(() => {
    if (!open) return

    restoreFocusRef.current = document.activeElement as HTMLElement | null
    // The panel itself is focused rather than the first control: the dialog's
    // name is read first that way, instead of jumping straight to "Cancel".
    panelRef.current?.focus()

    return () => {
      restoreFocusRef.current?.focus?.()
    }
  }, [open])

  // Escape to close, and Tab kept inside.
  useEffect(() => {
    if (!open) return

    function onKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        event.stopPropagation()
        onClose()
        return
      }
      if (event.key !== 'Tab') return

      const focusables = panelRef.current?.querySelectorAll<HTMLElement>(
        'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])',
      )
      if (!focusables || focusables.length === 0) return

      const first = focusables[0]
      const last = focusables[focusables.length - 1]
      if (!first || !last) return

      // Wrap at both ends, so Tab and Shift+Tab both stay inside.
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault()
        last.focus()
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault()
        first.focus()
      }
    }

    window.addEventListener('keydown', onKeyDown, true)
    return () => window.removeEventListener('keydown', onKeyDown, true)
  }, [open, onClose])

  // Stop the page behind scrolling under the overlay.
  useEffect(() => {
    if (!open) return
    const previous = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      document.body.style.overflow = previous
    }
  }, [open])

  if (!open) return null

  return createPortal(
    <div className="fixed inset-0 z-50 flex items-end justify-center p-0 sm:items-center sm:p-4">
      <div
        data-fixed-colors
        className="absolute inset-0 bg-ink-950/45 backdrop-blur-[2px] animate-fade-in"
        onClick={onClose}
        aria-hidden="true"
      />

      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={description ? descriptionId : undefined}
        tabIndex={-1}
        className={cn(
          'relative w-full rounded-t-2xl bg-white shadow-overlay outline-none animate-pop-in',
          'sm:rounded-2xl',
          // Full width at the bottom of a phone screen, where a thumb is;
          // centred and constrained from sm up.
          size === 'sm' ? 'sm:max-w-md' : 'sm:max-w-2xl',
          'max-h-[90dvh] overflow-y-auto',
        )}
      >
        <div className="flex items-start gap-4 border-b border-ink-100 px-5 py-4 sm:px-6">
          <div className="min-w-0 flex-1">
            <h2 id={titleId} className="text-base font-semibold tracking-tight text-ink-950">
              {title}
            </h2>
            {description && (
              <p id={descriptionId} className="mt-1 text-sm text-ink-600">
                {description}
              </p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="-mr-1.5 -mt-1 rounded-lg p-1.5 text-ink-400 transition-colors hover:bg-ink-100 hover:text-ink-700"
          >
            <X className="size-5" aria-hidden="true" />
          </button>
        </div>

        {children && <div className="px-5 py-5 sm:px-6">{children}</div>}

        {footer && (
          <div className="flex flex-col-reverse gap-2 rounded-b-2xl border-t border-ink-100 bg-ink-50/60 px-5 py-4 sm:flex-row sm:justify-end sm:px-6">
            {footer}
          </div>
        )}
      </div>
    </div>,
    document.body,
  )
}
