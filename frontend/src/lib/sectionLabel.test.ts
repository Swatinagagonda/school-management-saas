import { describe, expect, it } from 'vitest'
import { sectionLabel } from './sectionLabel'

describe('sectionLabel', () => {
  it('adds "Section" to a plain name, but never twice', () => {
    expect(sectionLabel('B')).toBe('Section B')
    expect(sectionLabel('Section B')).toBe('Section B')
    expect(sectionLabel('section b')).toBe('section b')
    // A name that only starts with the letters is still a plain name.
    expect(sectionLabel('Sectional')).toBe('Section Sectional')
  })
})
