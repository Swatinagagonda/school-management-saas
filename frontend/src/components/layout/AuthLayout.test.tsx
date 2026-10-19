import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { AuthLayout } from './AuthLayout'

const art = () => document.querySelectorAll('[data-illustration]')

/**
 * The artwork is opt-in. The doors in from the landing page ask for it; a
 * screen nobody thought about stays plain, like the rest of the app.
 */
describe('AuthLayout artwork', () => {
  it('is off unless asked for', () => {
    render(<AuthLayout title="Change password">form</AuthLayout>)
    expect(art()).toHaveLength(0)
    expect(screen.getByRole('heading', { name: 'Change password' })).toBeInTheDocument()
  })

  it('dresses the side panel when asked, keeping its words and hiding the drawings from screen readers', () => {
    render(<AuthLayout illustrated audience="family" title="Parent sign-in">form</AuthLayout>)
    expect(art().length).toBeGreaterThan(0)
    for (const piece of art()) expect(piece).toHaveAttribute('aria-hidden', 'true')
    expect(screen.getByText('Follow your child’s school life, any time.')).toBeInTheDocument()
  })
})
