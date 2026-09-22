import { render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ErrorBoundary } from './ErrorBoundary'

function Boom({ fail }: { fail: boolean }): React.ReactElement {
  if (fail) {
    throw new Error('Cannot read properties of undefined')
  }
  return <p>Everything is fine</p>
}

describe('ErrorBoundary', () => {
  beforeEach(() => {
    // React logs the caught error, and the boundary logs it again on purpose.
    // Silenced so a passing test does not print a red stack trace.
    vi.spyOn(console, 'error').mockImplementation(() => {})
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('renders its children when nothing throws', () => {
    render(
      <ErrorBoundary>
        <Boom fail={false} />
      </ErrorBoundary>,
    )

    expect(screen.getByText('Everything is fine')).toBeInTheDocument()
  })

  it('shows a recoverable message instead of a blank page', () => {
    render(
      <ErrorBoundary>
        <Boom fail />
      </ErrorBoundary>,
    )

    // The point of the boundary: without it React unmounts the whole tree and
    // the user is left looking at nothing at all.
    expect(screen.getByText(/ran into a problem/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /try again/i })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /dashboard/i })).toBeInTheDocument()
  })

  it('shows the message but never the stack', () => {
    render(
      <ErrorBoundary>
        <Boom fail />
      </ErrorBoundary>,
    )

    // The message sometimes names the real cause. A stack tells the user
    // nothing and an attacker a little.
    expect(
      screen.getByText('Cannot read properties of undefined'),
    ).toBeInTheDocument()
    expect(screen.queryByText(/at Boom/)).not.toBeInTheDocument()
  })

  it('a remount clears the error, which is how navigation resets it', () => {
    const { unmount } = render(
      <ErrorBoundary>
        <Boom fail />
      </ErrorBoundary>,
    )
    expect(screen.getByText(/ran into a problem/i)).toBeInTheDocument()
    unmount()

    // AppShell gives the boundary a key of the current path, so moving to
    // another screen discards the failed instance rather than carrying the
    // error forward onto every page after it.
    render(
      <ErrorBoundary>
        <Boom fail={false} />
      </ErrorBoundary>,
    )
    expect(screen.getByText('Everything is fine')).toBeInTheDocument()
  })
})
