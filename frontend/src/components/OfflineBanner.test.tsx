import { act, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { OfflineBanner } from './OfflineBanner'

afterEach(() => {
  vi.restoreAllMocks()
})

describe('OfflineBanner', () => {
  it('appears when the connection goes, and goes when it comes back', () => {
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(true)
    render(<OfflineBanner />)
    expect(screen.queryByRole('status')).not.toBeInTheDocument()

    act(() => { window.dispatchEvent(new Event('offline')) })
    expect(screen.getByRole('status')).toHaveTextContent('You are offline. Anything you save now will not reach the server.')

    act(() => { window.dispatchEvent(new Event('online')) })
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('dark writing on the amber, kept in the dark theme too', () => {
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)
    render(<OfflineBanner />)
    const banner = screen.getByRole('status')
    expect(banner).toHaveClass('bg-warning-500', 'text-ink-950')
    expect(banner).not.toHaveClass('text-white')
    expect(banner).toHaveAttribute('data-fixed-colors')
  })
})
