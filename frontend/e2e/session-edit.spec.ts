/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * Editing a session on Administration -> Academic sessions: Edit opens the
 * form filled in, a longer session saves, and a session shortened past a
 * day whose register is marked is refused with that day named. The page
 * passes the accessibility check in light and dark with the form open.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `sessions+${run}@e2e.test`, password: 'Sessions-Pass-2026' }

async function call<T>(api: APIRequestContext, path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api.post(API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

/** The last school day before today (Sunday skipped), as YYYY-MM-DD. */
function lastSchoolDay(): string {
  const d = new Date()
  do d.setDate(d.getDate() - 1)
  while (d.getDay() === 0)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

async function axe(page: Page, what: string) {
  await page.waitForTimeout(500)
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

test('edit a session: longer saves; shortening past a marked register is refused with the day named', async ({ page, request }) => {
  test.setTimeout(180_000)
  await call(request, '/auth/register-school', undefined, {
    schoolName: `Sessions School ${run}`, subdomain: `sessions-${run}`,
    adminFirstName: 'Swati', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, '/academics/classes', t, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })
  const asha = await call<{ id: string }>(request, '/students', t, {
    firstName: 'Asha', lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: '2026-04-01', sectionId: section.id,
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone: '+919845600001', relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const marked = lastSchoolDay()
  await call(request, '/attendance/mark', t, { sectionId: section.id, date: marked, override: false, records: [{ studentId: asha.id, status: 'PRESENT' }] })

  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'light') } catch {} })
  await page.setViewportSize({ width: 1366, height: 900 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
  await page.goto('/settings/sessions')

  // Longer: saved.
  await page.getByRole('button', { name: 'Edit 2026-2027' }).click()
  await expect(page.getByRole('heading', { name: 'Edit 2026-2027' })).toBeVisible()
  await expect(page.getByLabel(/^Start date/)).toHaveValue('2026-04-01')
  await page.getByLabel(/^End date/).fill('2027-04-15')
  await page.getByRole('button', { name: 'Save changes' }).click()
  await expect(page.getByText('01-04-2026 to 15-04-2027')).toBeVisible()

  // Shortened past the marked register: refused, the day named, the form kept open.
  await page.getByRole('button', { name: 'Edit 2026-2027' }).click()
  const later = new Date(marked)
  later.setDate(later.getDate() + 1)
  await page.getByLabel(/^Start date/).fill(later.toISOString().slice(0, 10))
  await page.getByRole('button', { name: 'Save changes' }).click()
  await expect(page.getByRole('alert')).toContainText('Attendance is already marked on')
  await expect(page.getByRole('alert')).toContainText('before the new start date')
  await expect(page.getByRole('heading', { name: 'Edit 2026-2027' })).toBeVisible()
  await axe(page, 'sessions page with the edit form and its message, light')

  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'dark'))
  await axe(page, 'the same, dark')

  // Nothing changed.
  await page.getByRole('button', { name: 'Cancel' }).click()
  await expect(page.getByText('01-04-2026 to 15-04-2027')).toBeVisible()
})
