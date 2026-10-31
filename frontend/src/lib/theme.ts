import { useCallback, useEffect, useState } from 'react'

/**
 * Light, dark, or the device's own setting.
 *
 * The choice is kept on this device only (localStorage, key "efs-theme").
 * With no choice made, or "system", the page follows the device and changes
 * with it. index.html applies the same rule before the first paint; this
 * module takes over once the app has loaded.
 */
export type ThemeChoice = 'light' | 'dark' | 'system'
export type Theme = 'light' | 'dark'

const KEY = 'efs-theme'
const QUERY = '(prefers-color-scheme: dark)'
/** Told to every useTheme on the page when the choice changes, so the top bar's button and the account menu agree. */
const CHANGED = 'efs-theme-changed'

/** The order the button moves through. */
export const NEXT: Record<ThemeChoice, ThemeChoice> = { light: 'dark', dark: 'system', system: 'light' }

export const LABEL: Record<ThemeChoice, string> = { light: 'Light', dark: 'Dark', system: 'Match device' }

function deviceIsDark(): boolean {
  return typeof window.matchMedia === 'function' && window.matchMedia(QUERY).matches
}

export function readChoice(): ThemeChoice {
  try {
    const stored = localStorage.getItem(KEY)
    return stored === 'light' || stored === 'dark' ? stored : 'system'
  } catch {
    // Private mode or blocked storage: follow the device, remember nothing.
    return 'system'
  }
}

export function resolve(choice: ThemeChoice): Theme {
  return choice === 'system' ? (deviceIsDark() ? 'dark' : 'light') : choice
}

export function apply(theme: Theme) {
  document.documentElement.setAttribute('data-theme', theme)
}

function store(choice: ThemeChoice) {
  try {
    if (choice === 'system') localStorage.removeItem(KEY)
    else localStorage.setItem(KEY, choice)
  } catch {
    // Not remembered; it still applies to this visit.
  }
}

/**
 * The current choice and theme, and ways to change it. Every place that uses
 * it on the page shares the one choice: a change in one updates the others.
 */
export function useTheme() {
  const [choice, setChoice] = useState<ThemeChoice>(readChoice)
  const [theme, setTheme] = useState<Theme>(() => resolve(readChoice()))

  useEffect(() => {
    const hear = (event: Event) => setChoice((event as CustomEvent<ThemeChoice>).detail)
    window.addEventListener(CHANGED, hear)
    return () => window.removeEventListener(CHANGED, hear)
  }, [])

  useEffect(() => {
    const next = resolve(choice)
    setTheme(next)
    apply(next)
    if (choice !== 'system' || typeof window.matchMedia !== 'function') return
    // Following the device: change when it changes.
    const media = window.matchMedia(QUERY)
    const follow = () => {
      const now = media.matches ? 'dark' : 'light'
      setTheme(now)
      apply(now)
    }
    media.addEventListener('change', follow)
    return () => media.removeEventListener('change', follow)
  }, [choice])

  /** Straight to one choice (the account menu's Light / Dark / Match device). */
  const choose = useCallback((next: ThemeChoice) => {
    store(next)
    setChoice(next)
    window.dispatchEvent(new CustomEvent<ThemeChoice>(CHANGED, { detail: next }))
  }, [])

  /** Light, dark, match device, light... (the public pages' button). */
  const cycle = useCallback(() => choose(NEXT[choice]), [choose, choice])

  /**
   * Light or dark, the opposite of what the screen shows now (the office's
   * top bar button). From "Match device" too: a dark device goes light.
   */
  const flip = useCallback(() => choose(theme === 'dark' ? 'light' : 'dark'), [choose, theme])

  return { choice, theme, cycle, choose, flip }
}
