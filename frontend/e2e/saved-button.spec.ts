/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * The Saved button: after a save the button turns green with a tick and
 * says "Saved". On a page that stays open (School profile) it goes back to
 * "Save changes" after a moment; on a form that closes (Academic sessions)
 * it says "Saved" first and then the form closes. The green button passes
 * the accessibility check in light and dark.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `saved+${run}@e2e.test`, password: 'Saved-Pass-2026' }

async function call<T>(api: APIRequestContext, path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api.post(API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

async function axe(page: Page, what: string) {
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

test('save buttons say Saved: back to normal on a page that stays, then closing on a form that closes', async ({ page, request }) => {
  test.setTimeout(120_000)
  await call(request, '/auth/register-school', undefined, {
    schoolName: `Saved School ${run}`, subdomain: `saved-${run}`,
    adminFirstName: 'Swati', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  })

  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'light') } catch {} })
  await page.setViewportSize({ width: 1366, height: 900 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  // A page that stays open.
  await page.goto('/settings/school')
  await page.getByLabel('City').fill('Mysuru')
  await page.getByRole('button', { name: 'Save changes' }).click()
  const saved = page.getByRole('button', { name: 'Saved' })
  await expect(saved).toBeVisible()
  await expect(saved).toBeDisabled()
  await expect(page.getByRole('status').filter({ hasText: 'Saved' })).toHaveCount(1)
  await axe(page, 'school profile with the Saved button, light')
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'dark'))
  await axe(page, 'the same, dark')
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'light'))
  await expect(page.getByRole('button', { name: 'Save changes' })).toBeVisible({ timeout: 5_000 })
  await expect(page.getByLabel('City')).toHaveValue('Mysuru')

  // A form that closes.
  await page.goto('/settings/sessions')
  await page.getByRole('button', { name: /^Edit / }).first().click()
  await expect(page.getByRole('heading', { name: /^Edit / })).toBeVisible()
  await page.getByLabel(/^End date/).fill('2027-04-15')
  await page.getByRole('button', { name: 'Save changes' }).click()
  await expect(page.getByRole('button', { name: 'Saved' })).toBeVisible()
  await expect(page.getByRole('heading', { name: /^Edit / })).toBeHidden()
  await expect(page.getByText(/to 15-04-2027/)).toBeVisible()
})
