import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ThemeMenu } from './ThemeMenu'
import { ThemeToggle } from './ThemeToggle'

const theme = () => document.documentElement.getAttribute('data-theme')

function device(dark: boolean) {
  vi.stubGlobal('matchMedia', () => ({ matches: dark, addEventListener: () => {}, removeEventListener: () => {} }))
}

function renderMenu() {
  render(<MemoryRouter><ThemeMenu /></MemoryRouter>)
  return screen.getByRole('button', { name: /^Theme:/ })
}

beforeEach(() => {
  localStorage.clear()
  document.documentElement.removeAttribute('data-theme')
})
afterEach(() => vi.unstubAllGlobals())

describe('ThemeMenu (the office: beside the bell and in the phone drawer)', () => {
  it('a sun/moon button named for the current choice, opening Light, Dark and Match device with that one ticked', async () => {
    device(true)
    const button = renderMenu()
    // No choice made: Match device, the default.
    expect(button).toHaveAccessibleName('Theme: Match device')
    expect(button).toHaveAttribute('aria-haspopup', 'menu')
    await userEvent.click(button)
    const choices = screen.getAllByRole('menuitemradio')
    expect(choices.map((c) => c.textContent)).toEqual(['Light', 'Dark', 'Match device'])
    expect(screen.getByRole('menuitemradio', { name: 'Match device' })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByRole('menuitemradio', { name: 'Light' })).toHaveAttribute('aria-checked', 'false')
  })

  it('works from the keyboard and remembers the choice for the next visit', async () => {
    device(false)
    const button = renderMenu()
    button.focus()
    await userEvent.keyboard('{Enter}')
    // Focus starts on Light; down once to Dark, then Enter.
    expect(screen.getByRole('menuitemradio', { name: 'Light' })).toHaveFocus()
    await userEvent.keyboard('{ArrowDown}{Enter}')
    expect(theme()).toBe('dark')
    expect(localStorage.getItem('efs-theme')).toBe('dark')
    expect(screen.getByRole('menuitemradio', { name: 'Dark' })).toHaveAttribute('aria-checked', 'true')
    expect(button).toHaveAccessibleName('Theme: Dark')
    // Escape closes it and returns to the button.
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
    expect(button).toHaveFocus()
  })

  it('Match device forgets the stored choice and follows the device again', async () => {
    device(true)
    localStorage.setItem('efs-theme', 'light')
    const button = renderMenu()
    expect(theme()).toBe('light')
    await userEvent.click(button)
    await userEvent.click(screen.getByRole('menuitemradio', { name: 'Match device' }))
    expect(localStorage.getItem('efs-theme')).toBeNull()
    expect(theme()).toBe('dark')
  })

  it('stays in step with any other theme control on the page', async () => {
    device(false)
    localStorage.setItem('efs-theme', 'light')
    render(<MemoryRouter><ThemeMenu /><ThemeToggle /></MemoryRouter>)
    await userEvent.click(screen.getByRole('button', { name: 'Theme: Light' }))
    await userEvent.click(screen.getByRole('menuitemradio', { name: 'Dark' }))
    expect(screen.getByTestId('theme-toggle')).toHaveAttribute('data-choice', 'dark')
  })
})
