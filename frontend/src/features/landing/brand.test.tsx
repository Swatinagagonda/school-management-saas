import { render } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { existsSync, readFileSync, statSync } from 'node:fs'
import { resolve } from 'node:path'
import { BrandLockup, BrandMark, BRAND_NAME } from './brand'
import favicon from '../../../public/favicon.svg?raw'
import icon from '../../../public/icon.svg?raw'
import maskable from '../../../public/icon-maskable.svg?raw'

// Read from disk: tests run with css: false, so a ?raw import of CSS comes back empty (2026-11-13).
const css = readFileSync(resolve(process.cwd(), 'src/index.css'), 'utf-8')

/** The logo (owner, 2026-11-19): two students form the trunk of a leafy tree, on an open book under a gold arc. */
const LOGO = resolve(process.cwd(), 'public/brand/logo-students.svg')
const GREENS = ['#3f8f2a', '#7dbb2e']
const TRUNK = '#7a4a21'
const ARC = '#e8a838'
const NAVY = '#1e3a6e'
const LEAF = 'M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z'
/** Earlier marks: never drawn again. */
const OLD_MARKS = ['M19.3 23.2c-3.3-1.9-7-2.3-10.8-1.3', 'M13 20c2.4-2.6 4.6-2.6 7 0', 'efs-mark', 'M32 50.5C30.6 45 30.3 39.5']

describe('The EasyFlowSchool logo', () => {
  it('is the two-students drawing, a vector, hidden from screen readers', () => {
    const { container } = render(<BrandMark />)
    const img = container.querySelector('img')!
    expect(img).toHaveClass('efs-logo')
    expect(img).toHaveAttribute('alt', '')
    expect(img).toHaveAttribute('aria-hidden', 'true')
    expect(img.getAttribute('src')).toBe('/brand/logo-students.svg')
    expect(img).toHaveAttribute('width', '128')
    expect(img).toHaveAttribute('height', '128')
  })

  it('is square, so the size the caller asks for (size-10) fits it as it is', () => {
    const { container } = render(<BrandMark className="size-10" />)
    expect(container.querySelector('img')).toHaveClass('size-10')
  })

  it('draws two students as the trunk, a leafy crown, the gold arc and the book; small and self-contained', () => {
    expect(existsSync(LOGO)).toBe(true)
    const svg = readFileSync(LOGO, 'utf-8')
    expect(statSync(LOGO).size).toBeLessThan(20_000)
    expect(svg).not.toMatch(/<image|href=|<script|<text/)
    // Two heads, side by side.
    expect(svg.match(/<circle [^>]*fill="#7a4a21"/g)).toHaveLength(2)
    expect(svg.split(LEAF).length - 1).toBeGreaterThanOrEqual(20)
    for (const green of GREENS) expect(svg).toContain(green)
    for (const colour of [ARC, NAVY, TRUNK]) expect(svg).toContain(colour)
  })

  it('no longer uses the earlier picture files', () => {
    for (const h of [48, 96, 144]) expect(existsSync(resolve(process.cwd(), `public/brand/logo-tree-${h}.webp`))).toBe(false)
  })

  it('gets a soft light edge on a dark background, so the navy book never vanishes', () => {
    expect(css).toMatch(/html\[data-theme="dark"\] \.efs-logo,\s*\.efs-on-dark \.efs-logo \{\s*filter: drop-shadow\(/)
    expect(css).not.toContain('--efs-logo-book')
  })

  it('keeps the name EasyFlowSchool beside it', () => {
    const { container } = render(<BrandLockup />)
    expect(BRAND_NAME).toBe('EasyFlowSchool')
    expect(container).toHaveTextContent('EasyFlowSchool')
    expect(container.querySelector('img.efs-logo')).not.toBeNull()
  })

  it('uses a simple drawn version on a white tile for the tab and app icons, readable at 16 px', () => {
    for (const [name, file] of [['favicon', favicon], ['icon', icon], ['maskable', maskable]] as const) {
      expect(file, name).toContain('aria-label="EasyFlowSchool"')
      expect(file, name).toContain('fill="#fff"')
      // The gold arc, the leaves in two greens, the trunk and the navy book.
      expect(file, name).toContain(ARC)
      expect(file, name).toContain(TRUNK)
      expect(file, name).toContain(NAVY)
      for (const green of GREENS) expect(file, name).toContain(green)
      expect(file.split(LEAF).length - 1, name).toBe(6)
      for (const old of OLD_MARKS) expect(file, name).not.toContain(old)
    }
    // The maskable icon fills its square and keeps the mark inside the safe middle.
    expect(maskable).toContain('scale(0.76)')
  })
})
