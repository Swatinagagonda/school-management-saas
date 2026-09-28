import { describe, expect, it } from 'vitest'
import { STATUS_LABELS, STATUS_ORDER } from './statusLabels'

describe('attendance status labels', () => {
  it('never uses "H", which readers take to mean holiday', () => {
    expect(Object.values(STATUS_LABELS).map((s) => s.short)).not.toContain('H')
    expect(STATUS_LABELS.HALF_DAY.short).toBe('HD')
  })

  it('gives every status a distinct shorthand', () => {
    const shorts = Object.values(STATUS_LABELS).map((s) => s.short)
    expect(new Set(shorts).size).toBe(shorts.length)
  })

  it('lists every status exactly once, present first', () => {
    expect([...STATUS_ORDER].sort()).toEqual(Object.keys(STATUS_LABELS).sort())
    expect(STATUS_ORDER[0]).toBe('PRESENT')
  })
})
