import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

/**
 * The Who it's for drawings (owner, 2026-11-13): original flat artwork in
 * public/landing/art. Each is a small, self-contained SVG in the card's 4:3
 * shape, with nothing loaded from elsewhere and no invented numbers.
 */
const FILES = ['who-owners', 'who-office', 'who-teachers', 'who-parents']
// From the frontend folder: under jsdom, import.meta.url is not a file address (2026-11-13).
const read = (name: string) => readFileSync(resolve(process.cwd(), `public/landing/art/${name}.svg`), 'utf-8')

describe('Who it’s for drawings', () => {
  it.each(FILES)('%s is a small 4:3 SVG that loads nothing else', (name) => {
    const svg = read(name)
    expect(svg).toMatch(/^<svg xmlns="http:\/\/www\.w3\.org\/2000\/svg" viewBox="0 0 320 240"/)
    expect(svg.length).toBeLessThan(8000)
    expect(svg).not.toMatch(/<image|href=|<script|url\(/)
    // No numbers written in the picture.
    const words = [...svg.matchAll(/<text[^>]*>([^<]*)<\/text>/g)].map((m) => m[1])
    // Character codes like &#8377; (the rupee sign) are not numbers in the picture.
    for (const w of words) expect((w ?? '').replace(/&#\d+;/g, '')).not.toMatch(/\d/)
  })

  it('each drawing shows its card’s work', () => {
    expect(read('who-teachers')).toMatch(/>P<\/text>.*>A<\/text>/s)
    expect(read('who-parents')).toContain('>Present</text>')
    expect(read('who-office')).toContain('&#8377;')
    expect(read('who-owners')).toContain('&#8377;')
  })
})
