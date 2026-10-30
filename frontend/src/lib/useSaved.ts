import { useCallback, useEffect, useRef, useState } from 'react'

/** How long a form that stays open shows "Saved". */
const SHOWN_MS = 2000
/** How long a form that closes after saving shows "Saved" first. */
export const BEFORE_CLOSE_MS = 700

/**
 * "Saved" on a save button: call markSaved() when the save succeeds and pass
 * `saved` to the Button. It turns back after two seconds, or as soon as the
 * form is edited again (call reset()). Never set on a failed save.
 *
 * For a form that closes or moves on after saving, `markSavedThen(next)`
 * shows "Saved" for a moment first, so the person still sees it worked.
 * Where other forms can be opened during that moment, call finishNow()
 * when opening one: the saved form closes first, so it cannot close the
 * new one a moment later.
 */
export function useSaved() {
  const [saved, setSaved] = useState(false)
  const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)
  const pending = useRef<(() => void) | undefined>(undefined)

  useEffect(() => () => clearTimeout(timer.current), [])

  const markSaved = useCallback(() => {
    clearTimeout(timer.current)
    setSaved(true)
    timer.current = setTimeout(() => setSaved(false), SHOWN_MS)
  }, [])

  const markSavedThen = useCallback((next: () => void) => {
    clearTimeout(timer.current)
    setSaved(true)
    pending.current = next
    timer.current = setTimeout(() => {
      pending.current = undefined
      setSaved(false)
      next()
    }, BEFORE_CLOSE_MS)
  }, [])

  const reset = useCallback(() => {
    clearTimeout(timer.current)
    pending.current = undefined
    setSaved(false)
  }, [])

  const finishNow = useCallback(() => {
    const next = pending.current
    reset()
    next?.()
  }, [reset])

  return { saved, markSaved, markSavedThen, reset, finishNow }
}
