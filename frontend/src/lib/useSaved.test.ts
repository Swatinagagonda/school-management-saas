import { act, renderHook } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { BEFORE_CLOSE_MS, useSaved } from './useSaved'

beforeEach(() => vi.useFakeTimers())
afterEach(() => vi.useRealTimers())

describe('useSaved', () => {
  it('markSaved shows Saved for two seconds, then goes back', () => {
    const { result } = renderHook(() => useSaved())
    expect(result.current.saved).toBe(false)
    act(() => result.current.markSaved())
    expect(result.current.saved).toBe(true)
    act(() => vi.advanceTimersByTime(1999))
    expect(result.current.saved).toBe(true)
    act(() => vi.advanceTimersByTime(1))
    expect(result.current.saved).toBe(false)
  })

  it('saving again restarts the two seconds', () => {
    const { result } = renderHook(() => useSaved())
    act(() => result.current.markSaved())
    act(() => vi.advanceTimersByTime(1500))
    act(() => result.current.markSaved())
    act(() => vi.advanceTimersByTime(1500))
    expect(result.current.saved).toBe(true)
  })

  it('markSavedThen shows Saved briefly, then runs the next step once', () => {
    const next = vi.fn()
    const { result } = renderHook(() => useSaved())
    act(() => result.current.markSavedThen(next))
    expect(result.current.saved).toBe(true)
    expect(next).not.toHaveBeenCalled()
    act(() => vi.advanceTimersByTime(BEFORE_CLOSE_MS))
    expect(next).toHaveBeenCalledOnce()
    expect(result.current.saved).toBe(false)
  })

  it('reset clears it at once, and leaving the page cancels the next step', () => {
    const next = vi.fn()
    const { result, unmount } = renderHook(() => useSaved())
    act(() => result.current.markSaved())
    act(() => result.current.reset())
    expect(result.current.saved).toBe(false)
    act(() => result.current.markSavedThen(next))
    unmount()
    vi.advanceTimersByTime(BEFORE_CLOSE_MS)
    expect(next).not.toHaveBeenCalled()
  })
  it('finishNow runs a waiting next step at once and only once; with nothing waiting it does nothing', () => {
    const next = vi.fn()
    const { result } = renderHook(() => useSaved())
    act(() => result.current.finishNow())
    act(() => result.current.markSavedThen(next))
    act(() => result.current.finishNow())
    expect(next).toHaveBeenCalledOnce()
    expect(result.current.saved).toBe(false)
    act(() => vi.advanceTimersByTime(BEFORE_CLOSE_MS))
    expect(next).toHaveBeenCalledOnce()
  })
})
