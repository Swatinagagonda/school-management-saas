/// <reference lib="dom" />
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * Step E, the office on a phone: a bottom bar with Home, the reader's three
 * everyday pages and Menu; the page you are on lit; the end of a page never
 * under it; phones only. The top bar keeps the school's mark (the name is in
 * the Menu drawer) and a shorter trial badge.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `phone+${run}@e2e.test`, password: 'Phone-Bar-Pass-2026' }

async function call<T>(api: APIRequestContext, path: string, token: string | undefined, data: unknown): Promise<T> {
  const response = await api.post(API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `POST ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

const sideways = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)

test("a phone's bottom bar: Home, Students, Attendance, Fees and Menu for the office", async ({ page, request }) => {
  test.setTimeout(120_000)
  await call(request, '/auth/register-school', undefined, {
    schoolName: `Phone Bar School ${run}`, subdomain: `phonebar-${run}`,
    adminFirstName: 'Divya', adminLastName: 'Shet', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, '/academics/classes', t, { name: 'Grade 2', numericLevel: 2 })
  const section = await call<{ id: string }>(request, `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })
  for (const [first, phone] of [['Anu', '+919845000811'], ['Bala', '+919845000812'], ['Chitra', '+919845000813']]) {
    await call(request, '/students', t, {
      firstName: first, lastName: 'Shet', dateOfBirth: '2019-01-01', gender: 'FEMALE', admissionDate: '2026-06-01', sectionId: section.id,
      guardians: [{ firstName: 'Parent', lastName: first, phone, relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
    })
  }

  await page.setViewportSize({ width: 360, height: 740 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email', { exact: true }).fill(admin.email)
  await page.getByLabel('Password', { exact: true }).fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  const bar = page.getByRole('navigation', { name: 'Quick' })
  await expect(bar).toBeVisible()
  await expect(bar.getByRole('listitem')).toHaveText(['Home', 'Students', 'Attendance', 'Fees', 'Menu'])
  await expect(bar.getByRole('link', { name: /^Home/ })).toHaveAttribute('aria-current', 'page')
  expect(await sideways(page)).toBeLessThanOrEqual(0)

  // The top bar: the school's mark, no cut-off name; the trial in a few words.
  const header = page.locator('header').first()
  await expect(header.getByRole('link', { name: 'Dashboard' })).toBeVisible()
  await expect(header.getByText(`Phone Bar School ${run}`)).toBeHidden()
  await expect(header.getByRole('button', { name: /^\d+ days?$|^Ends today$/ })).toBeVisible()

  // One tap to Students; it lights, and the end of the list sits above the bar.
  await bar.getByRole('link', { name: 'Students' }).click()
  await expect(page).toHaveURL(/\/students$/)
  await expect(bar.getByRole('link', { name: 'Students' })).toHaveAttribute('aria-current', 'page')
  await expect(page.getByText(/Showing 1–3 of 3 students/)).toBeVisible()
  await page.evaluate(() => window.scrollTo(0, document.documentElement.scrollHeight))
  const next = (await page.getByRole('button', { name: 'Next' }).boundingBox())!
  const barTop = (await bar.boundingBox())!.y
  expect(next.y + next.height).toBeLessThanOrEqual(barTop)

  // Fees, then Menu opens the full menu.
  await bar.getByRole('link', { name: 'Fees' }).click()
  await expect(page).toHaveURL(/\/fees$/)
  await expect(bar.getByRole('link', { name: 'Fees' })).toHaveAttribute('aria-current', 'page')
  await bar.getByRole('button', { name: 'Menu' }).click()
  const drawer = page.getByRole('dialog', { name: 'Navigation' })
  await expect(drawer).toBeVisible()
  await expect(drawer.getByText(`Phone Bar School ${run}`)).toBeVisible()
  await drawer.getByRole('link', { name: 'Dashboard' }).click()
  await expect(drawer).toBeHidden()
  await expect(bar.getByRole('link', { name: /^Home/ })).toHaveAttribute('aria-current', 'page')

  // Phones only: from tablet width the bar goes; the trial badge says it in full; the school's mark
  // keeps its size, nothing over it.
  await page.setViewportSize({ width: 768, height: 900 })
  await expect(bar).toBeHidden()
  await expect(header.getByRole('button', { name: /days? left|Trial ends today/ })).toBeVisible()
  const mark = (await header.getByRole('link', { name: 'Dashboard' }).boundingBox())!
  const search = (await header.getByRole('combobox').first().boundingBox())!
  expect(search.x).toBeGreaterThanOrEqual(mark.x + mark.width)
})
