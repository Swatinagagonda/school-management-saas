import { useLocation } from 'react-router-dom'

/** Prints where the router ended up, so redirects can be asserted. */
export function Where({ label }: { label: string }) {
  const location = useLocation()
  return (
    <p>
      {label} at {location.pathname}
    </p>
  )
}
