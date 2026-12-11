import { describe, expect, it, vi } from 'vitest'
import { myStaffItems } from './myStaffItems'

/** My salary slips and My ID card, in the account menu for staff only (owner, 2026-11-18). */
describe('myStaffItems', () => {
  it('gives a staff member My salary slips and My ID card', () => {
    const onIdCard = vi.fn()
    const items = myStaffItems({ staffMember: true }, onIdCard)
    expect(items.map((i) => ('label' in i ? i.label : ''))).toEqual(['My salary slips', 'My ID card'])
    expect(items[0]).toMatchObject({ kind: 'link', to: '/my/salary-slips' })
    const card = items[1]!
    if (card.kind === 'button') card.onSelect()
    expect(onIdCard).toHaveBeenCalledTimes(1)
  })

  it('gives nobody else either: a parent, the Super Admin, no one signed in', () => {
    expect(myStaffItems({ staffMember: false }, vi.fn())).toEqual([])
    expect(myStaffItems({}, vi.fn())).toEqual([])
    expect(myStaffItems(null, vi.fn())).toEqual([])
  })
})

/* The principal has neither (owner, 2026-12-07). */
describe('My salary slips and My ID card: not for the principal', () => {
  it('a principal on the staff list gets neither; a teacher keeps both', () => {
    expect(myStaffItems({ staffMember: true, roles: ['PRINCIPAL'] }, vi.fn())).toEqual([])
    expect(myStaffItems({ staffMember: true, roles: ['TEACHER'] }, vi.fn()).map((i) => 'label' in i ? i.label : '')).toEqual(['My salary slips', 'My ID card'])
  })
})

