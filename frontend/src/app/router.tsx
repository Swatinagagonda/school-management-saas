import { createBrowserRouter } from 'react-router-dom'
import { SystemStatusPage } from '@/features/system/SystemStatusPage'

/**
 * Route tree.
 *
 * Phase 1 has a single route. Phase 3 adds /login and route guards; Phase 5
 * adds the authenticated app shell with its nested routes. Routes are created
 * by the phase that needs them rather than stubbed in advance.
 */
export const router = createBrowserRouter([
  {
    path: '/',
    element: <SystemStatusPage />,
  },
])
