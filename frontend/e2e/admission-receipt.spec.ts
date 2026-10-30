/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Download, type Page } from '@playwright/test'
import fs from 'node:fs'

/**
 * The admission receipt: a child admitted through the form opens on their
 * page with "is admitted" and a button that saves the receipt; the same
 * receipt is on the page's own button later, and only the just-admitted
 * page shows the note. Both downloads are real PDFs. The page passes the
 * accessibility check in light and dark with the note showing.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `receipt+${run}@e2e.test`, password: 'Receipt-Pass-2026' }

async function call<T>(api: APIRequestContext, path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api.post(API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

async function axe(page: Page, what: string) {
  await page.waitForTimeout(500)
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

async function isPdf(download: Download) {
  expect(download.suggestedFilename()).toMatch(/^admission-receipt-.+\.pdf$/)
  const bytes = fs.readFileSync(await download.path())
  expect(bytes.subarray(0, 5).toString()).toBe('%PDF-')
}

test('admit a child, save the admission receipt from the note, and again later from the page', async ({ page, request }) => {
  test.setTimeout(150_000)
  await call(request, '/auth/register-school', undefined, {
    schoolName: `Receipt School ${run}`, subdomain: `receipt-${run}`,
    adminFirstName: 'Swati', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, '/academics/classes', t, { name: 'Grade 5', numericLevel: 5 })
  await call(request, `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })

  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'light') } catch {} })
  await page.setViewportSize({ width: 1366, height: 900 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  // Admit through the form.
  await page.goto('/students/new')
  await page.getByLabel(/^First name/).first().fill('Asha')
  await page.getByLabel(/^Last name/).first().fill('Rao')
  await page.getByLabel(/^Date of birth/).fill('2016-06-15')
  await page.locator('#gender').selectOption('FEMALE')
  await page.getByLabel(/^Admission date/).fill('2026-04-01')
  await page.locator('#classId').selectOption({ label: 'Grade 5' })
  await page.locator('#sectionId').selectOption({ label: 'A' })
  await page.getByRole('button', { name: 'Add guardian' }).click()
  const guardianCard = page.locator('div.rounded-md.border').filter({ hasText: 'Guardian 1' })
  await guardianCard.getByLabel(/^Phone/).fill('+91 98457 00011')
  await guardianCard.getByLabel(/^First name/).fill('Lata')
  await guardianCard.getByLabel(/^Last name/).fill('Rao')
  await page.getByRole('button', { name: 'Admit student' }).click()
  await expect(page).toHaveURL(/\/students\/[0-9a-f-]{36}$/)

  // The note, and the receipt from it.
  await expect(page.getByText('Asha Rao is admitted.')).toBeVisible()
  await axe(page, 'just-admitted student page, light')
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'dark'))
  await axe(page, 'the same, dark')
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'light'))
  const first = page.waitForEvent('download')
  await page.getByRole('button', { name: 'Save admission receipt (PDF)' }).click()
  await isPdf(await first)
  await expect(page.getByText("Asha Rao's admission receipt is in your downloads.")).toBeVisible()

  // Later: no note, and the page's own button.
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Asha Rao' })).toBeVisible()
  await expect(page.getByText('Asha Rao is admitted.')).toHaveCount(0)
  const again = page.waitForEvent('download')
  await page.getByRole('button', { name: 'Admission receipt (PDF)' }).click()
  await isPdf(await again)
})
