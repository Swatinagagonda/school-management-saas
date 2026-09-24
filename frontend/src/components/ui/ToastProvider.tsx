import { CircleAlert, CircleCheck, Info, X } from 'lucide-react'
import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { cn } from '@/lib/cn'

export type ToastTone = 'success' | 'error' | 'info'

interface Toast {
  id: number
  tone: ToastTone
  message: string
}

interface ToastApi {
  success: (message: string) => void
  error: (message: string) => void
  info: (message: string) => void
}

const ToastContext = createContext<ToastApi | null>(null)

/** How long a toast stays. Errors linger: they are read, not glanced at. */
const DURATIONS: Record<ToastTone, number> = {
  success: 4000,
  info: 5000,
  error: 8000,
}

const TONES: Record<ToastTone, { chip: string; icon: typeof Info }> = {
  success: { chip: 'border-success-100 bg-success-50 text-success-700', icon: CircleCheck },
  error: { chip: 'border-danger-100 bg-danger-50 text-danger-700', icon: CircleAlert },
  info: { chip: 'border-info-100 bg-info-50 text-info-600', icon: Info },
}

/**
 * Transient feedback, replacing `window.alert` for failures and giving
 * successful actions an acknowledgement they mostly did not have.
 *
 * <h2>It is a live region, not just a box</h2>
 *
 * A toast is the one piece of UI that appears without the user looking at it,
 * so a sighted user notices it and a screen-reader user does not -- unless the
 * container is a live region that existed before the message arrived. The
 * region is therefore always rendered, empty, and toasts are appended into it.
 *
 * Errors are `role="alert"` and `assertive`; successes are `polite` and wait
 * for a pause. An assertive success interrupts whatever the user was being
 * told, to say something they already know they did.
 */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<Toast[]>([])

  const dismiss = useCallback((id: number) => {
    setToasts((current) => current.filter((toast) => toast.id !== id))
  }, [])

  const push = useCallback((tone: ToastTone, message: string) => {
    // Date.now() collides when two toasts are pushed in the same millisecond,
    // which duplicate-keys the list and drops one.
    const id = nextId++
    setToasts((current) => [...current, { id, tone, message }])
  }, [])

  const api = useMemo<ToastApi>(
    () => ({
      success: (message) => push('success', message),
      error: (message) => push('error', message),
      info: (message) => push('info', message),
    }),
    [push],
  )

  return (
    <ToastContext.Provider value={api}>
      {children}

      <div
        // Bottom on a phone, where it does not cover the header; top-right on
        // a desktop, where the bottom of the window is often off-screen.
        className="pointer-events-none fixed inset-x-0 bottom-0 z-[60] flex flex-col items-center gap-2 p-4 sm:inset-x-auto sm:bottom-auto sm:right-0 sm:top-0 sm:items-end"
      >
        <div aria-live="polite" aria-atomic="false" className="contents">
          {toasts
            .filter((toast) => toast.tone !== 'error')
            .map((toast) => (
              <ToastCard key={toast.id} toast={toast} onDismiss={dismiss} />
            ))}
        </div>

        <div aria-live="assertive" aria-atomic="false" className="contents">
          {toasts
            .filter((toast) => toast.tone === 'error')
            .map((toast) => (
              <ToastCard key={toast.id} toast={toast} onDismiss={dismiss} />
            ))}
        </div>
      </div>
    </ToastContext.Provider>
  )
}

let nextId = 1

function ToastCard({ toast, onDismiss }: { toast: Toast; onDismiss: (id: number) => void }) {
  const { chip, icon: Icon } = TONES[toast.tone]

  useEffect(() => {
    const timer = window.setTimeout(() => onDismiss(toast.id), DURATIONS[toast.tone])
    return () => window.clearTimeout(timer)
  }, [toast.id, toast.tone, onDismiss])

  return (
    <div
      // role=alert on errors so they are announced even where a live region
      // was registered too late.
      role={toast.tone === 'error' ? 'alert' : 'status'}
      className={cn(
        'pointer-events-auto flex w-full max-w-sm items-start gap-2.5 rounded-lg border px-4 py-3 shadow-raised',
        chip,
      )}
    >
      <Icon className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
      <p className="min-w-0 flex-1 text-sm">{toast.message}</p>
      <button
        type="button"
        onClick={() => onDismiss(toast.id)}
        aria-label="Dismiss"
        className="-mr-1 -mt-0.5 rounded p-1 hover:bg-ink-950/5"
      >
        <X className="size-4" aria-hidden="true" />
      </button>
    </div>
  )
}

/** Transient feedback. Never use for anything the user must act on. */
export function useToast(): ToastApi {
  const toast = useContext(ToastContext)
  if (!toast) {
    throw new Error('useToast must be used inside a ToastProvider')
  }
  return toast
}
