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

/** The logo (owner's picture, 2026-11-19): a leafy tree growing from an open book under a gold arc. */
const SIZES = [48, 96, 144]
const GREENS = ['#3f8f2a', '#7dbb2e']
const TRUNK = '#7a4a21'
const ARC = '#e8a838'
const NAVY = '#1e3a6e'
const LEAF = 'M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z'
/** Earlier marks: never drawn again. */
const OLD_MARKS = ['M19.3 23.2c-3.3-1.9-7-2.3-10.8-1.3', 'M13 20c2.4-2.6 4.6-2.6 7 0', 'efs-mark', 'M32 50.5C30.6 45 30.3 39.5']

describe('The EasyFlowSchool logo', () => {
  it("is the owner's picture, sharp on every screen, hidden from screen readers", () => {
    const { container } = render(<BrandMark />)
    const img = container.querySelector('img')!
    expect(container.querySelector('svg')).toBeNull()
    expect(img).toHaveClass('efs-logo')
    expect(img).toHaveAttribute('alt', '')
    expect(img).toHaveAttribute('aria-hidden', 'true')
    expect(img.getAttribute('src')).toBe('/brand/logo-tree-96.webp')
    expect(img.getAttribute('srcset')).toBe(SIZES.map((h, i) => `/brand/logo-tree-${h}.webp ${i + 1}x`).join(', '))
    // Its own shape, a little wider than tall, so nothing jumps while it loads.
    expect(img).toHaveAttribute('width', '58')
    expect(img).toHaveAttribute('height', '48')
  })

  it('is sized by height and keeps its shape: size-10 becomes h-10 w-auto', () => {
    const { container } = render(<BrandMark className="size-10" />)
    const img = container.querySelector('img')!
    expect(img).toHaveClass('h-10', 'w-auto')
    expect(img).not.toHaveClass('size-10')
  })

  it('has its three picture files, each small', () => {
    for (const h of SIZES) {
      const file = resolve(process.cwd(), `public/brand/logo-tree-${h}.webp`)
      expect(existsSync(file), file).toBe(true)
      expect(statSync(file).size, file).toBeLessThan(40_000)
    }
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
