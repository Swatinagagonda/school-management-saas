/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Download, type Page } from '@playwright/test'
import fs from 'node:fs'

/**
 * Staff ID cards: the blood group goes in on the staff form; "Staff ID card"
 * on a staff member's page opens a preview of their card -- the designation
 * under the name, STAFF on a solid strip along the bottom -- with Print and
 * Download PDF; "ID cards" on the Staff list does the same for everyone
 * working here. On the ID card design page the school chooses which staff
 * details print and previews a staff card. Someone who has left has no card.
 * The pages pass the accessibility check in light and dark.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `staffcards+${run}@e2e.test`, password: 'Staff-Cards-Pass-2026' }

async function call<T>(api: APIRequestContext, path: string, token?: string, data?: unknown, method: 'post' | 'patch' = 'post'): Promise<T> {
  const response = await api[method](API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

async function axe(page: Page, what: string) {
  await page.waitForTimeout(500)
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

async function bothThemes(page: Page, what: string) {
  await axe(page, `${what}, light`)
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'dark'))
  await axe(page, `${what}, dark`)
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'light'))
}

async function isPdf(download: Download) {
  const bytes = fs.readFileSync(await download.path())
  expect(bytes.subarray(0, 5).toString()).toBe('%PDF-')
  expect(bytes.length).toBeGreaterThan(5_000)
}

/** The colour a few pixels in from the bottom right of a card picture: the STAFF strip on a staff card (its QR code is bottom left). */
async function stripColour(page: Page, alt: string): Promise<number[]> {
  return page.getByRole('img', { name: alt }).evaluate((img: HTMLImageElement) => {
    const canvas = document.createElement('canvas')
    canvas.width = img.naturalWidth
    canvas.height = img.naturalHeight
    const g = canvas.getContext('2d')!
    g.drawImage(img, 0, 0)
    return Array.from(g.getImageData(img.naturalWidth - 20, img.naturalHeight - 12, 1, 1).data.slice(0, 3))
  })
}

/** Yellow (#F2B705), the strip under navy, give or take the picture's smoothing. */
function isYellow([r, g, b]: number[]) {
  return Math.abs(r! - 242) < 20 && Math.abs(g! - 183) < 20 && b! < 60
}

test('staff ID cards: one from the staff page, everyone from the list, the staff details chosen on the design page', async ({ page, request }) => {
  test.setTimeout(150_000)
  await call(request, '/auth/register-school', undefined, {
    schoolName: `Staff Card School ${run}`, subdomain: `staffcards-${run}`,
    adminFirstName: 'Swati', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, '/auth/login', undefined, admin)
  const hire = (firstName: string, designation: string, phone: string, department?: string) =>
    call<{ id: string; employeeNumber: string }>(request, '/staff', t, {
      firstName, lastName: 'Narayanan', gender: 'FEMALE', phone, designation, staffType: 'TEACHING',
      joiningDate: '2019-06-01', dateOfBirth: '1985-02-14', address: '45 Private Lane', department,
    })
  const lakshmi = await hire('Lakshmi', 'Senior Teacher', '+919845711001', 'Mathematics')
  await hire('Meera', 'Office Assistant', '+919845711002')
  const gone = await hire('Gita', 'Driver', '+919845711003')
  await call(request, `/staff/${gone.id}/status`, t, { status: 'RESIGNED', reason: 'Moved away' }, 'patch')

  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'light') } catch {} })
  await page.setViewportSize({ width: 1366, height: 900 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  // The blood group, on the staff form; shown on the page after saving.
  await page.goto(`/staff/${lakshmi.id}/edit`)
  await expect(page.getByLabel('Blood group')).toBeVisible()
  await page.getByLabel('Blood group').fill('B+')
  await page.getByRole('button', { name: 'Save changes' }).click()
  await expect(page).toHaveURL(new RegExp(`/staff/${lakshmi.id}$`))
  await expect(page.getByText('B+', { exact: true })).toBeVisible()

  // One card from the staff member's page: the picture, then a real PDF.
  await page.getByRole('button', { name: 'Staff ID card' }).click()
  const card = 'Staff ID card for Lakshmi Narayanan'
  await expect(page.getByRole('img', { name: card })).toBeVisible()
  await expect.poll(async () => isYellow(await stripColour(page, card))).toBe(true)
  await bothThemes(page, 'the staff ID card preview')
  const one = page.waitForEvent('download')
  await page.getByRole('button', { name: 'Download PDF' }).click()
  const file = await one
  expect(file.suggestedFilename()).toBe(`staff-id-card-${lakshmi.employeeNumber}.pdf`)
  await isPdf(file)
  await expect(page.getByText("Lakshmi Narayanan's ID card is in your downloads.")).toBeVisible()
  await page.getByRole('button', { name: 'Close', exact: true }).last().click()

  // Someone who has left: no card.
  await page.goto(`/staff/${gone.id}`)
  await expect(page.getByRole('heading', { name: 'Gita Narayanan' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Staff ID card' })).toHaveCount(0)

  // Everyone's cards from the Staff list: the two working here, on one page.
  await page.goto('/staff')
  await page.getByRole('button', { name: 'ID cards', exact: true }).click()
  const dialog = page.getByRole('dialog', { name: 'Staff ID cards' })
  await expect(dialog.getByRole('img', { name: 'First page of the staff ID cards' })).toBeVisible()
  await expect(dialog).toContainText('2 cards on 1 A4 page.')
  const all = page.waitForEvent('download')
  await dialog.getByRole('button', { name: 'Download PDF' }).click()
  const allFile = await all
  expect(allFile.suggestedFilename()).toBe('staff-id-cards.pdf')
  await isPdf(allFile)
  await page.getByRole('button', { name: 'Close', exact: true }).last().click()

  // The design page: staff details of their own, and a staff card preview.
  await page.goto('/settings/id-card-design')
  const staffDetails = page.getByRole('group', { name: 'Details on staff cards' })
  await expect(staffDetails).toContainText('Personal phone, home address, date of birth, salary and Aadhaar never are.')
  await staffDetails.getByLabel('Date of joining').uncheck()
  await page.getByRole('radio', { name: 'Staff card' }).click()
  await page.getByLabel('Preview with a staff member').fill('Laks')
  await page.getByRole('button', { name: /Lakshmi Narayanan/ }).click()
  const preview = 'Staff ID card preview for Lakshmi Narayanan'
  await expect(page.getByRole('img', { name: preview })).toBeVisible()
  await expect.poll(async () => isYellow(await stripColour(page, preview))).toBe(true)
  await bothThemes(page, 'the ID card design page, staff card')
  await page.getByRole('button', { name: 'Save changes' }).click()
  await expect(page.getByTestId('last-changed')).toContainText('Last changed by Swati Office on')
  await page.reload()
  await expect(page.getByRole('group', { name: 'Details on staff cards' }).getByLabel('Date of joining')).not.toBeChecked()
  await expect(page.getByRole('group', { name: 'Details on staff cards' }).getByLabel('Employee ID')).toBeChecked()
})
