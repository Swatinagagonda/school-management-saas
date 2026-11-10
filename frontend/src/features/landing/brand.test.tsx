import { render } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { BrandLockup, BrandMark, BRAND_NAME } from './brand'
import favicon from '../../../public/favicon.svg?raw'
import icon from '../../../public/icon.svg?raw'
import maskable from '../../../public/icon-maskable.svg?raw'

/** Logo C (owner's pick, 2026-11-10): a rounded "E" whose middle bar is a wave, on the blue-to-teal tile. */
const E_SHAPE = 'M27.5 11.5h-11a3.5 3.5 0 0 0-3.5 3.5v10a3.5 3.5 0 0 0 3.5 3.5h11'
const WAVE = 'M13 20c2.4-2.6 4.6-2.6 7 0s4.6 2.6 7 0'

describe('The EasyFlowSchool mark', () => {
  it('draws the rounded E with a wave on the blue-to-teal tile, hidden from screen readers', () => {
    const { container } = render(<BrandMark />)
    const svg = container.querySelector('svg')!
    expect(svg).toHaveAttribute('aria-hidden', 'true')
    const paths = [...svg.querySelectorAll('path')].map((p) => p.getAttribute('d'))
    expect(paths).toEqual([E_SHAPE, WAVE])
    const stops = [...svg.querySelectorAll('stop')].map((s) => s.getAttribute('stop-color') ?? s.getAttribute('stopColor'))
    expect(stops).toEqual(['#1d4ed8', '#0d9488'])
  })

  it('keeps the name EasyFlowSchool beside it', () => {
    const { container } = render(<BrandLockup />)
    expect(BRAND_NAME).toBe('EasyFlowSchool')
    expect(container).toHaveTextContent('EasyFlowSchool')
    expect(container.querySelector('svg')).not.toBeNull()
  })

  it('is the same mark in the browser tab icon and the app icons, named EasyFlowSchool', () => {
    for (const [name, file] of [['favicon', favicon], ['icon', icon], ['maskable', maskable]] as const) {
      expect(file, name).toContain(E_SHAPE)
      expect(file, name).toContain(WAVE)
      expect(file, name).toContain('#1d4ed8')
      expect(file, name).toContain('#0d9488')
      expect(file, name).toContain('aria-label="EasyFlowSchool"')
      expect(file, name).not.toContain('School Management')
    }
    // The maskable icon fills its square and keeps the E inside the safe middle.
    expect(maskable).toContain('scale(0.8)')
  })
})
