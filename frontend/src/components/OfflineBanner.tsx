import { WifiOff } from 'lucide-react'
import { useEffect, useState } from 'react'

/**
 * Says so when the browser has lost its connection.
 *
 * Worth a banner in this product specifically. Attendance is marked from a
 * phone, often in a corridor or a yard where the signal drops, and the failure
 * without this is silent and misleading: the register looks saved, the request
 * never left, and nobody finds out until the day's attendance is missing.
 *
 * `navigator.onLine` is a weak signal -- it reports whether there is a network
 * interface, not whether anything is reachable -- so this is only ever shown
 * as information. Nothing is blocked on it, because a false negative would
 * stop a teacher working on a connection that was fine.
 */
export function OfflineBanner() {
  const [offline, setOffline] = useState(() => !navigator.onLine)

  useEffect(() => {
    const goOffline = () => setOffline(true)
    const goOnline = () => setOffline(false)

    window.addEventListener('offline', goOffline)
    window.addEventListener('online', goOnline)
    return () => {
      window.removeEventListener('offline', goOffline)
      window.removeEventListener('online', goOnline)
    }
  }, [])

  if (!offline) return null

  return (
    // Dark writing on the amber: white on it was too faint to read (contrast under 4.5). Fixed colours,
    // so the dark theme does not turn the writing light on the same amber.
    <div
      role="status"
      data-fixed-colors
      className="flex items-center justify-center gap-2 bg-warning-500 px-4 py-2 text-center text-sm font-medium text-ink-950"
    >
      <WifiOff className="size-4 shrink-0" aria-hidden="true" />
      <span>
        You are offline. Anything you save now will not reach the server.
      </span>
    </div>
  )
}
