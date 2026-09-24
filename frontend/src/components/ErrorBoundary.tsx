import { TriangleAlert } from 'lucide-react'
import { Component, type ErrorInfo, type ReactNode } from 'react'
import { Button } from '@/components/ui/Button'

interface Props {
  children: ReactNode
}

interface State {
  error: Error | null
}

/**
 * Stops one broken component taking the whole app down.
 *
 * Without this, a render error unmounts the entire tree and the user is left
 * looking at a white page with no indication that anything happened, let alone
 * what to do. React has no hook equivalent: catching a render error still
 * requires a class.
 *
 * Wrapped around the routed content rather than the whole app, so the header
 * and navigation survive and the user can go somewhere else -- an error
 * boundary at the root would take the way out down with the thing that broke.
 *
 * It holds no reset logic of its own. The caller gives it a `key` of the
 * current path, so React discards the instance on navigation and a failed
 * screen does not leave every subsequent one looking broken. Clearing the
 * error in `componentDidUpdate` instead would mean a second render on every
 * update, to handle a case remounting already covers.
 */
export class ErrorBoundary extends Component<Props, State> {
  state: State = { error: null }

  static getDerivedStateFromError(error: Error): State {
    return { error }
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    // Phase 17 replaces this with real error tracking. Until then the console
    // is the only record, and swallowing it entirely would make a production
    // failure undiagnosable.
    console.error('Unhandled render error:', error, info.componentStack)
  }

  render() {
    if (!this.state.error) {
      return this.props.children
    }

    return (
      <div className="mx-auto max-w-lg px-4 py-16 text-center">
        <div className="mx-auto flex size-12 items-center justify-center rounded-full bg-danger-50 text-danger-600">
          <TriangleAlert className="size-6" aria-hidden="true" />
        </div>

        <h1 className="mt-4 text-lg font-semibold text-ink-900">
          This screen ran into a problem
        </h1>
        <p className="mt-1.5 text-sm text-ink-600">
          Nothing you entered has been lost from the server. You can try again,
          or move to another screen.
        </p>

        {/* The message, not the stack: it sometimes names the real cause, and
            a stack trace on screen tells a user nothing and an attacker a
            little. */}
        <p className="mt-4 break-words rounded-md bg-ink-50 px-3 py-2 text-left font-mono text-xs text-ink-600">
          {this.state.error.message}
        </p>

        <div className="mt-6 flex justify-center gap-3">
          <Button onClick={() => this.setState({ error: null })}>Try again</Button>
          <Button variant="secondary" onClick={() => window.location.assign('/')}>
            Go to dashboard
          </Button>
        </div>
      </div>
    )
  }
}
