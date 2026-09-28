import { useParams } from 'react-router-dom'
import { childScope, meScope, type PortalScope } from '@/api/endpoints/portal'

/**
 * The scope a portal page is showing, taken from its route.
 *
 * Parent routes carry `:childId`; student routes carry nothing, so on a
 * student route this is always `me` and there is no parameter a student
 * could edit to reach someone else. Either way the server re-derives who may
 * be read on every request.
 */
export function usePortalScope(): PortalScope {
  const { childId } = useParams()
  return childId ? childScope(childId) : meScope
}

/** The route prefix for a scope's pages. */
export function scopePath(scope: PortalScope): string {
  return scope.kind === 'me' ? '/portal/me' : `/portal/children/${scope.childId}`
}
