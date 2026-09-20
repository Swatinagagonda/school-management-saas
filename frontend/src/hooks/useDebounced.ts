import { useEffect, useState } from 'react'

/**
 * Delays a rapidly-changing value.
 *
 * <p>Used by the student search box: without it, every keystroke fires a
 * request, so typing "ayesha" sends six queries and the results flicker as
 * out-of-order responses arrive.
 */
export function useDebounced<T>(value: T, delayMs = 300): T {
  const [debounced, setDebounced] = useState(value)

  useEffect(() => {
    const timer = setTimeout(() => setDebounced(value), delayMs)
    // Clearing on change is what makes this a debounce rather than a queue of
    // pending updates.
    return () => clearTimeout(timer)
  }, [value, delayMs])

  return debounced
}
