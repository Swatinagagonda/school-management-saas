import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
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

/**
 * The public doors' side panel (owner, 2026-11-11): the main page's corridor
 * photo under a dark veil, the tree logo and three clear points.
 */
describe('AuthLayout photo panel', () => {
  const panel = () => screen.getByTestId('auth-artwork')

  it('shows the corridor photo, lazily, hidden from screen readers, under a dark veil', () => {
    render(<AuthLayout illustrated title="Welcome back">form</AuthLayout>)
    const img = panel().querySelector('img')!
    expect(img.getAttribute('src')).toContain('school-corridor')
    // Lazy: on a phone the panel is hidden, so the photo is never downloaded.
    expect(img).toHaveAttribute('loading', 'lazy')
    expect(img).toHaveAttribute('alt', '')
    expect(img.closest('[aria-hidden="true"]')).not.toBeNull()
    expect(panel().querySelector('[class*="bg-linear-to-b"][class*="from-navy-950"]')).not.toBeNull()
    // Same look in dark mode, and the logo gets a soft light edge on the dark panel.
    expect(panel()).toHaveAttribute('data-fixed-colors')
    expect(panel()).toHaveClass('efs-on-dark')
    expect(panel().querySelector('img.efs-logo')).not.toBeNull()
  })

  it('no longer draws the lamp, the books or the role drawings', () => {
    render(<AuthLayout illustrated role="principal" title="Principal sign-in">form</AuthLayout>)
    expect(panel().querySelectorAll('svg:not(.efs-logo)').length).toBe(
      panel().querySelectorAll('li svg').length,
    )
  })

  it.each([
    ['staff', undefined],
    ['family', undefined],
    ['staff', 'principal'],
    ['staff', 'staff'],
    ['family', 'parent'],
    ['family', 'student'],
  ] as const)('gives the %s door (%s) exactly three points', (audience, role) => {
    render(<AuthLayout illustrated audience={audience} role={role} title="Sign in">form</AuthLayout>)
    expect(panel().querySelectorAll('li')).toHaveLength(3)
  })

  it('never promises what is still being tested', () => {
    for (const role of ['principal', 'staff', 'parent', 'student'] as const) {
      const { unmount } = render(<AuthLayout illustrated role={role} title="Sign in">form</AuthLayout>)
      expect(panel().textContent).not.toMatch(/online payment|defaulter/i)
      unmount()
    }
  })
})

describe('AuthLayout plain panel', () => {
  it('keeps the logo readable on navy', () => {
    render(<AuthLayout title="Change password">form</AuthLayout>)
    expect(document.querySelector('aside')).toHaveClass('efs-on-dark')
  })
})

describe('Logo on a dark panel', () => {
  it('gives the logo a soft light edge wherever efs-on-dark is set (2026-11-19: the owner’s picture)', () => {
    // Read from disk: tests run with css: false, so a ?raw import of CSS comes back empty (2026-11-13).
    const css = readFileSync(resolve(process.cwd(), 'src/index.css'), 'utf-8')
    expect(css).toMatch(/\.efs-on-dark \.efs-logo\s*\{\s*filter: drop-shadow\(/)
  })
})

describe('AuthLayout on a phone or tablet', () => {
  it('shows the tree logo and the name in the card, never the old graduation cap', () => {
    render(<AuthLayout illustrated audience="family" title="Parent & Student Portal">form</AuthLayout>)
    const brand = screen.getByTestId('auth-card-brand')
    expect(brand).toHaveClass('lg:hidden')
    expect(brand.querySelector('img.efs-logo')).not.toBeNull()
    expect(brand).toHaveTextContent('EasyFlowSchool · Portal')
  })

  it('keeps the logo even when the page has its own icon', () => {
    render(<AuthLayout title="Platform sign-in" icon={<svg data-testid="own-icon" />}>form</AuthLayout>)
    expect(screen.getByTestId('auth-card-brand').querySelector('img.efs-logo')).not.toBeNull()
    expect(screen.getByTestId('own-icon')).toBeInTheDocument()
    expect(document.querySelector('.lucide-graduation-cap')).toBeNull()
  })
})
