import { render } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { BrandLockup, BrandMark, BRAND_NAME } from './brand'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import favicon from '../../../public/favicon.svg?raw'
import icon from '../../../public/icon.svg?raw'
import maskable from '../../../public/icon-maskable.svg?raw'

// Read from disk: tests run with css: false, so a ?raw import of CSS comes back empty (2026-11-13).
const css = readFileSync(resolve(process.cwd(), 'src/index.css'), 'utf-8')

/** The logo (owner's pick, 2026-11-10): a leafy tree growing from an open book. */
const TRUNK = '#7a4a21'
const GREENS = ['#3f8f2a', '#7dbb2e']
const LEAF = 'M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z'
/** Earlier marks: never drawn again. */
const OLD_MARKS = ['M19.3 23.2c-3.3-1.9-7-2.3-10.8-1.3', 'M13 20c2.4-2.6 4.6-2.6 7 0', 'efs-mark']

describe('The EasyFlowSchool logo', () => {
  it('draws a full green crown on a brown trunk over an open book, with no tile, hidden from screen readers', () => {
    const { container } = render(<BrandMark />)
    const svg = container.querySelector('svg')!
    expect(svg).toHaveAttribute('aria-hidden', 'true')
    expect(svg).toHaveClass('efs-logo')
    expect(svg.querySelector('rect')).toBeNull()
    const leaves = [...svg.querySelectorAll('path')].filter((p) => p.getAttribute('d') === LEAF)
    expect(leaves.length).toBeGreaterThanOrEqual(12)
    expect(new Set(leaves.map((l) => l.getAttribute('fill')))).toEqual(new Set(GREENS))
    expect([...svg.querySelectorAll(`path[stroke="${TRUNK}"]`)]).toHaveLength(3)
    // The book's colours come from variables, so dark mode can lighten them.
    const strokes = [...svg.querySelectorAll('path')].map((p) => p.getAttribute('stroke') ?? '')
    expect(strokes.filter((s) => s.includes('--efs-logo-book'))).toHaveLength(3)
    expect(strokes.filter((s) => s.includes('--efs-logo-gold'))).toHaveLength(2)
  })

  it('lightens the book in dark mode so it never vanishes on a dark background', () => {
    // Shared with dark panels (.efs-on-dark) since 2026-11-11.
    expect(css).toMatch(/html\[data-theme="dark"\] \.efs-logo,\s*\.efs-on-dark \.efs-logo \{\s*--efs-logo-book: #c7d7f5;\s*--efs-logo-gold: #f0c050;/)
  })

  it('keeps the name EasyFlowSchool beside it', () => {
    const { container } = render(<BrandLockup />)
    expect(BRAND_NAME).toBe('EasyFlowSchool')
    expect(container).toHaveTextContent('EasyFlowSchool')
    expect(container.querySelector('svg.efs-logo')).not.toBeNull()
  })

  it('uses a simpler tree on a white tile for the tab and app icons, readable at 16 px', () => {
    for (const [name, file] of [['favicon', favicon], ['icon', icon], ['maskable', maskable]] as const) {
      expect(file, name).toContain('aria-label="EasyFlowSchool"')
      expect(file, name).toContain('fill="#fff"')
      expect(file, name).toContain(TRUNK)
      for (const green of GREENS) expect(file, name).toContain(green)
      expect(file.split(LEAF).length - 1, name).toBe(5)
      for (const old of OLD_MARKS) expect(file, name).not.toContain(old)
    }
    // The maskable icon fills its square and keeps the tree inside the safe middle.
    expect(maskable).toContain('scale(0.76)')
  })
})
