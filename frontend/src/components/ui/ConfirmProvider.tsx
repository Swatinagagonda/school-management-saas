import { createContext, useCallback, useContext, useRef, useState, type ReactNode } from 'react'
import { Button } from './Button'
import { Modal } from './Modal'

export interface ConfirmOptions {
  title: string
  /** The consequence, in a sentence. Shown under the title. */
  description?: string
  /** The label on the confirming button. Name the action, not "OK". */
  confirmLabel?: string
  cancelLabel?: string
  /** Destructive actions get the danger button. */
  tone?: 'default' | 'danger'
}

type ConfirmFn = (options: ConfirmOptions) => Promise<boolean>

const ConfirmContext = createContext<ConfirmFn | null>(null)

/**
 * Replaces `window.confirm` across the app.
 *
 * The native dialog was wrong here for four reasons, none of them cosmetic:
 * it cannot be styled or translated, it blocks the main thread, it renders
 * outside the page so it is invisible to component tests, and on a phone it
 * appears as a browser-chrome alert that looks like it came from somewhere
 * other than the app.
 *
 * The hook keeps the promise shape of the thing it replaces, so a call site
 * reads almost identically:
 *
 * ```ts
 * if (!(await confirm({ title: 'Delete Grade 5?' }))) return
 * ```
 *
 * The resolver is held in a ref rather than in state: it is not rendered, and
 * storing a function in state means React calls it as a lazy initialiser.
 */
export function ConfirmProvider({ children }: { children: ReactNode }) {
  const [options, setOptions] = useState<ConfirmOptions | null>(null)
  const resolverRef = useRef<((confirmed: boolean) => void) | null>(null)

  const confirm = useCallback<ConfirmFn>((next) => {
    setOptions(next)
    return new Promise<boolean>((resolve) => {
      resolverRef.current = resolve
    })
  }, [])

  const settle = useCallback((confirmed: boolean) => {
    setOptions(null)
    resolverRef.current?.(confirmed)
    resolverRef.current = null
  }, [])

  return (
    <ConfirmContext.Provider value={confirm}>
      {children}

      <Modal
        open={options !== null}
        onClose={() => settle(false)}
        title={options?.title ?? ''}
        description={options?.description}
        footer={
          <>
            <Button variant="secondary" onClick={() => settle(false)}>
              {options?.cancelLabel ?? 'Cancel'}
            </Button>
            <Button
              variant={options?.tone === 'danger' ? 'danger' : 'primary'}
              onClick={() => settle(true)}
            >
              {options?.confirmLabel ?? 'Confirm'}
            </Button>
          </>
        }
      />
    </ConfirmContext.Provider>
  )
}

/**
 * Asks the user to confirm, resolving true or false.
 *
 * Dismissing the dialog -- Escape, the backdrop, the close button -- resolves
 * false, so a caller never has to distinguish "cancelled" from "closed". The
 * promise always settles; an unanswered dialog would leave the caller's
 * `await` hanging forever.
 */
export function useConfirm(): ConfirmFn {
  const confirm = useContext(ConfirmContext)
  if (!confirm) {
    throw new Error('useConfirm must be used inside a ConfirmProvider')
  }
  return confirm
}
