import { act, renderHook } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useTheme } from './theme'

beforeEach(() => {
  localStorage.clear()
  document.documentElement.removeAttribute('data-theme')
  vi.stubGlobal('matchMedia', () => ({ matches: false, addEventListener: () => {}, removeEventListener: () => {} }))
})

describe('Choosing a theme straight away (the account menu)', () => {
  it('applies the choice, and it is still there for the next visit', () => {
    const { result, unmount } = renderHook(() => useTheme())
    act(() => result.current.choose('dark'))
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')
    expect(localStorage.getItem('efs-theme')).toBe('dark')
    unmount()

    // As after a reload.
    const again = renderHook(() => useTheme())
    expect(again.result.current.choice).toBe('dark')
  })

  it('"Match device" forgets the stored choice and follows the device', () => {
    localStorage.setItem('efs-theme', 'dark')
    const { result } = renderHook(() => useTheme())
    act(() => result.current.choose('system'))
    expect(localStorage.getItem('efs-theme')).toBeNull()
    expect(document.documentElement.getAttribute('data-theme')).toBe('light')
  })
})

describe('One choice for the whole page', () => {
  it('a change from one place reaches the others at once (the menu beside the bell and the one in the drawer)', () => {
    const bar = renderHook(() => useTheme())
    const menu = renderHook(() => useTheme())
    act(() => bar.result.current.choose('dark'))
    expect(menu.result.current.choice).toBe('dark')
    act(() => menu.result.current.choose('system'))
    expect(bar.result.current.choice).toBe('system')
  })
})

