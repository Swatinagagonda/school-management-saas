/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * The enquiries card on the dashboard: the open enquiries, a booked visit
 * first with its day, the counts, and a row that opens the enquiry. Record
 * enquiry opens the form there and the new one joins the card. The
 * dashboard passes the accessibility check in light and dark.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `enquirycard+${run}@e2e.test`, password: 'Enquiry-Card-2026' }

async function call<T>(api: APIRequestContext, path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api.post(API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

function tomorrow(): string {
  const d = new Date()
  d.setDate(d.getDate() + 1)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

async function axe(page: Page, what: string) {
  await page.waitForTimeout(500)
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

test('the dashboard lists open enquiries, a booked visit first; Record enquiry adds one there', async ({ page, request }) => {
  test.setTimeout(120_000)
  await call(request, '/auth/register-school', undefined, {
    schoolName: `Enquiry Card School ${run}`, subdomain: `enqcard-${run}`,
    adminFirstName: 'Swati', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, '/auth/login', undefined, admin)
  const family = (child: string, parent: string, phone: string) => ({
    childFirstName: child, childLastName: 'Rao', parentFirstName: parent, parentLastName: 'Rao',
    relationship: 'MOTHER', phone, source: 'WALK_IN',
  })
  await call(request, '/enquiries', t, family('Meera', 'Lata', '+919845011111'))
  const tara = await call<{ id: string }>(request, '/enquiries', t, family('Tara', 'Uma', '+919845022222'))
  await call(request, `/enquiries/${tara.id}/status`, t, { status: 'VISIT_BOOKED', visitOn: tomorrow(), visitTime: '10:30' })

  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'light') } catch {} })
  await page.setViewportSize({ width: 1366, height: 900 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  const card = page.getByTestId('enquiries-card')
  await expect(card.getByRole('heading', { name: 'Enquiries 2 open' })).toBeVisible()
  await expect(card.getByText('New 1 · Contacted 0 · Visit booked 1')).toBeVisible()
  const rows = card.getByRole('list', { name: 'Open enquiries' }).getByRole('button')
  await expect(rows).toHaveCount(2)
  await expect(rows.nth(0)).toHaveAccessibleName('Tara Rao, Visit booked, Visit tomorrow 10:30')
  await expect(rows.nth(1)).toHaveAccessibleName('Meera Rao, New')
  await axe(page, 'dashboard with the enquiries card, light')
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'dark'))
  await axe(page, 'the same, dark')
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'light'))

  // A row opens the enquiry.
  await rows.nth(1).click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.getByRole('heading', { name: 'Meera Rao' })).toBeVisible()
  await dialog.getByRole('button', { name: 'Close' }).last().click()
  await expect(dialog).toBeHidden()

  // Record enquiry, from the card.
  await card.getByRole('button', { name: 'Record enquiry' }).click()
  const form = page.getByRole('dialog')
  await form.locator('#enq-child-first').fill('Kabir')
  await form.locator('#enq-child-last').fill('Das')
  await form.locator('#enq-parent-first').fill('Nisha')
  await form.locator('#enq-parent-last').fill('Das')
  await form.locator('#enq-phone').fill('9845033333')
  await form.getByRole('button', { name: 'Record enquiry' }).click()
  await expect(form).toBeHidden()
  await expect(card.getByRole('heading', { name: 'Enquiries 3 open' })).toBeVisible()
  await expect(rows.nth(1)).toHaveAccessibleName('Kabir Das, New')
})
