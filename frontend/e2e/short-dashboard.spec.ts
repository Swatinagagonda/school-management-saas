/// <reference lib="dom" />
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * Step D, a short dashboard: the long figures fold under "School figures"
 * (one click, remembered), the cards under the top row sit in two columns the
 * browser balances instead of leaving a gap, and nothing is wider than a
 * 360 px phone, folded or open.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `short+${run}@e2e.test`, password: 'Short-Dashboard-Pass-2026' }

async function call<T>(api: APIRequestContext, path: string, token: string | undefined, data: unknown): Promise<T> {
  const response = await api.post(API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `POST ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

const overflow = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
const box = async (page: Page, heading: string) =>
  (await page.getByRole('heading', { name: heading, exact: true }).locator('xpath=ancestor::*[contains(@class, "rounded")][1]').boundingBox())!

test('the long figures fold under School figures; the columns balance; nothing too wide on a phone', async ({ page, request }) => {
  test.setTimeout(120_000)
  await call(request, '/auth/register-school', undefined, {
    schoolName: `Short School ${run}`, subdomain: `short-${run}`,
    adminFirstName: 'Leela', adminLastName: 'Pai', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, '/academics/classes', t, { name: 'Grade 3', numericLevel: 3 })
  const section = await call<{ id: string }>(request, `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })
  await call(request, '/students', t, {
    firstName: 'Ira', lastName: 'Pai', dateOfBirth: '2018-02-01', gender: 'FEMALE', admissionDate: '2026-06-01', sectionId: section.id,
    guardians: [{ firstName: 'Mala', lastName: 'Pai', phone: '+919845000711', relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })

  await page.setViewportSize({ width: 1366, height: 900 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email', { exact: true }).fill(admin.email)
  await page.getByLabel('Password', { exact: true }).fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  // The top row: today's rings beside Quick links. Under it, the rest in two columns the browser
  // balances by real height: never uneven by more than one card can be (a card is never split).
  await expect(page.getByRole('heading', { name: 'Needs your attention' })).toBeVisible()
  const quick = await box(page, 'Quick links')
  const studentsToday = await box(page, 'Students today')
  expect(quick.x).toBeGreaterThan(studentsToday.x + studentsToday.width)
  expect(Math.abs(quick.y - studentsToday.y)).toBeLessThan(4)
  const flow = await page.locator('[data-dashboard-flow]').evaluate((el) => {
    const cards = [...el.children].map((c) => c.getBoundingClientRect()).filter((b) => b.height > 0)
    const bottoms: Record<number, number> = {}
    for (const b of cards) bottoms[Math.round(b.left)] = Math.max(bottoms[Math.round(b.left)] ?? 0, b.bottom)
    const ends = Object.values(bottoms)
    return { columns: ends.length, uneven: Math.max(...ends) - Math.min(...ends), tallest: Math.max(...cards.map((b) => b.height)) }
  })
  expect(flow.columns).toBe(2)
  expect(flow.uneven).toBeLessThanOrEqual(flow.tallest)

  // Folded by default, saying what is inside.
  const figures = page.getByRole('button', { name: /School figures/ })
  await expect(figures).toHaveAttribute('aria-expanded', 'false')
  await expect(figures).toContainText('Class by class')
  await expect(page.getByRole('heading', { name: 'Class by class' })).toHaveCount(0)
  expect(await overflow(page)).toBeLessThanOrEqual(0)

  // One click opens them, from the keyboard too; remembered after a reload.
  await figures.focus()
  await page.keyboard.press('Enter')
  await expect(figures).toHaveAttribute('aria-expanded', 'true')
  for (const name of ['Class by class', 'Income and expenses', 'Twelve months', 'Recent payments']) {
    await expect(page.getByRole('heading', { name, exact: true }), name).toBeVisible()
  }
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Class by class' })).toBeVisible()

  // A 360 px phone, open and folded: nothing wider than the screen.
  await page.setViewportSize({ width: 360, height: 780 })
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Twelve months' })).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)
  await page.getByRole('button', { name: /School figures/ }).click()
  await expect(page.getByRole('heading', { name: 'Class by class' })).toHaveCount(0)
  expect(await overflow(page)).toBeLessThanOrEqual(0)
})
