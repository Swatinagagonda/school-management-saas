import { describe, expect, it } from 'vitest'
import type { IdCardDesignView } from '@/api/endpoints/idCardDesign'
import { CARD_THEMES, contrast } from './cardThemes'
import { newStyleName, startingOptions } from './newStyle'

function design(brandColour: string, staffBrandColour = brandColour): IdCardDesignView {
  return {
    brandColour, staffBrandColour, fields: ['CLASS_SECTION', 'ROLL_NUMBER'], staffFields: [],
    choices: { fields: ['CLASS_SECTION', 'ROLL_NUMBER', 'BLOOD_GROUP', 'VALID_TILL'], staffFields: ['EMPLOYEE_ID', 'DEPARTMENT'] },
  } as unknown as IdCardDesignView
}

describe('A new style’s starting options (easy flow step 8, 2026-12-06)', () => {
  const colours = [...CARD_THEMES.map((t) => t.mainColour), '#1E6B3A', '#6B3E1F', '#111827', '#1D4ED8', '#5B21B6',
    '#FFEE99', '#FFFFFF', 'not a colour']

  it('every starting colour set passes the readable-text rule the server checks, for student and staff cards', () => {
    for (const colour of colours) {
      for (const kind of ['STUDENT', 'STAFF'] as const) {
        const o = startingOptions(design(colour), kind)
        expect(contrast(o.textColour!, o.backgroundColour!), `${colour} ${kind}: text on background`).toBeGreaterThanOrEqual(4.5)
        expect(contrast(o.textColour!, o.secondColour!), `${colour} ${kind}: text on the second colour`).toBeGreaterThanOrEqual(4.5)
        expect(contrast('#FFFFFF', o.mainColour!), `${colour} ${kind}: white on the band`).toBeGreaterThanOrEqual(4.5)
      }
    }
  })

  it('upright, plain, a round photo, the back on with the signature line last; never a code', () => {
    const o = startingOptions(design('#7A1F2B'), 'STUDENT')
    expect(o).toMatchObject({ orientation: 'UPRIGHT', background: 'PLAIN', photoShape: 'ROUND', back: true })
    expect(o.backDetails?.at(-1)).toBe('SIGNATURE_LINE')
    expect(JSON.stringify(o)).not.toMatch(/QR|BARCODE/i)
  })

  it("the school's details for that kind; all the offered ones when none are set", () => {
    expect(startingOptions(design('#7A1F2B'), 'STUDENT').details).toEqual(['CLASS_SECTION', 'ROLL_NUMBER'])
    expect(startingOptions(design('#7A1F2B'), 'STAFF').details).toEqual(['EMPLOYEE_ID', 'DEPARTMENT'])
  })

  it('the staff cards use their own colour', () => {
    expect(startingOptions(design('#7A1F2B', '#0F5E63'), 'STAFF').mainColour).toBe('#0F5E63')
    expect(startingOptions(design('#7A1F2B', '#0F5E63'), 'STUDENT').mainColour).toBe('#7A1F2B')
  })

  it('names: "New student style", then the next free number, counted per kind', () => {
    expect(newStyleName('STUDENT', [])).toBe('New student style')
    expect(newStyleName('STUDENT', ['new student style', 'New student style 2'])).toBe('New student style 3')
    expect(newStyleName('STAFF', ['New student style'])).toBe('New staff style')
  })
})
