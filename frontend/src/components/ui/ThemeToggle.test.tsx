import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ThemeToggle } from './ThemeToggle'

/** A stand-in for the device's own setting, which a test can change. */
function device(dark: boolean) {
  const listeners = new Set<() => void>()
  const media = {
    matches: dark,
    media: '(prefers-color-scheme: dark)',
    addEventListener: (_: string, fn: () => void) => listeners.add(fn),
    removeEventListener: (_: string, fn: () => void) => listeners.delete(fn),
  }
  vi.stubGlobal('matchMedia', () => media)
  return {
    switchTo(nowDark: boolean) {
      media.matches = nowDark
      listeners.forEach((fn) => fn())
    },
  }
}

const theme = () => document.documentElement.getAttribute('data-theme')
const button = () => screen.getByTestId('theme-toggle')

beforeEach(() => {
  localStorage.clear()
  document.documentElement.removeAttribute('data-theme')
})
afterEach(() => vi.unstubAllGlobals())

describe('ThemeToggle', () => {
  it('with no choice made, follows the device, and says what pressing will do', () => {
    device(true)
    render(<ThemeToggle />)
    expect(theme()).toBe('dark')
    expect(button()).toHaveAccessibleName('Theme: Match device. Switch to Light')
  })

  it('moves light → dark → match device → light, remembering each choice on this device', async () => {
    device(false)
    render(<ThemeToggle />)

    await userEvent.click(button())
    expect(theme()).toBe('light')
    expect(localStorage.getItem('efs-theme')).toBe('light')
    expect(button()).toHaveAccessibleName('Theme: Light. Switch to Dark')

    await userEvent.click(button())
    expect(theme()).toBe('dark')
    expect(localStorage.getItem('efs-theme')).toBe('dark')

    await userEvent.click(button())
    // Back to the device (light here); nothing stored.
    expect(theme()).toBe('light')
    expect(localStorage.getItem('efs-theme')).toBeNull()
    expect(button()).toHaveAccessibleName('Theme: Match device. Switch to Light')
  })

  it('announces the new mode and shows it briefly', async () => {
    device(false)
    render(<ThemeToggle />)
    await userEvent.click(button())
    await userEvent.click(button())
    expect(screen.getByRole('status')).toHaveTextContent('Dark mode on')
    expect(screen.getByText('Dark mode')).toBeInTheDocument()
  })

  it('a stored choice wins over the device', () => {
    device(true)
    localStorage.setItem('efs-theme', 'light')
    render(<ThemeToggle />)
    expect(theme()).toBe('light')
    expect(button()).toHaveAttribute('data-choice', 'light')
  })

  it('when following the device, changes as the device changes', () => {
    const setting = device(false)
    render(<ThemeToggle />)
    expect(theme()).toBe('light')
    act(() => setting.switchTo(true))
    expect(theme()).toBe('dark')
  })

  it('is a large enough target to tap', () => {
    device(false)
    render(<ThemeToggle />)
    expect(button().className).toContain('size-11')
  })
})

describe('ThemeToggle twoWay (the office top bar)', () => {
  const sw = () => screen.getByTestId('theme-switch')

  it('one click each way between light and dark, remembered on this device', async () => {
    device(false)
    localStorage.setItem('efs-theme', 'light')
    render(<ThemeToggle twoWay />)
    expect(sw()).toHaveAccessibleName('Switch to dark mode')
    await userEvent.click(sw())
    expect(theme()).toBe('dark')
    expect(localStorage.getItem('efs-theme')).toBe('dark')
    expect(sw()).toHaveAccessibleName('Switch to light mode')
    expect(screen.getByRole('status')).toHaveTextContent('Dark mode on')
    await userEvent.click(sw())
    expect(theme()).toBe('light')
    expect(localStorage.getItem('efs-theme')).toBe('light')
    // Never to Match device: that is in the account menu.
    await userEvent.click(sw())
    await userEvent.click(sw())
    expect(localStorage.getItem('efs-theme')).toBe('light')
  })

  it('from Match device, the first click goes to the opposite of what the screen shows: a dark device goes light', async () => {
    device(true)
    render(<ThemeToggle twoWay />)
    expect(theme()).toBe('dark')
    expect(sw()).toHaveAttribute('data-choice', 'system')
    expect(sw()).toHaveAccessibleName('Switch to light mode')
    await userEvent.click(sw())
    expect(theme()).toBe('light')
    expect(localStorage.getItem('efs-theme')).toBe('light')
  })

  it('...and a light device goes dark', async () => {
    device(false)
    render(<ThemeToggle twoWay />)
    await userEvent.click(sw())
    expect(theme()).toBe('dark')
    expect(localStorage.getItem('efs-theme')).toBe('dark')
  })

  it('stays in step with every other place on the page that changes the theme', async () => {
    device(false)
    localStorage.setItem('efs-theme', 'light')
    render(<><ThemeToggle twoWay /><ThemeToggle /></>)
    const threeWay = screen.getByTestId('theme-toggle')
    await userEvent.click(sw())
    // The other button heard the change: it now says Dark.
    expect(threeWay).toHaveAttribute('data-choice', 'dark')
    expect(threeWay).toHaveAccessibleName('Theme: Dark. Switch to Match device')
    await userEvent.click(threeWay)
    expect(sw()).toHaveAttribute('data-choice', 'system')
  })
})

