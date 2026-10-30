/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * Phone sign-in for families: the office gives a mother a login with no
 * email and no password ("With a code sent to their mobile"); she opens the
 * parent sign-in page, types her number, and signs in with the code. In test
 * mode the code is shown on the page. A wrong code says so. The page passes
 * the accessibility check in light and dark at each step.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `phone+${run}@e2e.test`, password: 'Phone-Pass-2026' }
// A fresh ten-digit mobile for each run: each number gets three codes in fifteen minutes.
const mobile = `9${String(Date.now()).slice(-9)}`

async function call<T>(api: APIRequestContext, path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api.post(API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

async function axe(page: Page, what: string) {
  await page.waitForTimeout(400)
  for (const theme of ['light', 'dark']) {
    await page.evaluate((t) => document.documentElement.setAttribute('data-theme', t), theme)
    // Colours fade over; measure once they have arrived.
    await page.waitForTimeout(500)
    const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
    expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), `${what}, ${theme}`).toEqual([])
  }
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'light'))
}

test('the office makes a phone-only parent login; the parent signs in with a code', async ({ page, request, browser }) => {
  test.setTimeout(150_000)
  await call(request, '/auth/register-school', undefined, {
    schoolName: `Phone School ${run}`, subdomain: `phone-${run}`,
    adminFirstName: 'Swati', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, '/academics/classes', t, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })
  const asha = await call<{ id: string; guardians: { id: string }[] }>(request, '/students', t, {
    firstName: 'Asha', lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: '2026-04-01', sectionId: section.id,
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone: `+91 ${mobile.slice(0, 5)} ${mobile.slice(5)}`,
      relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })

  // The office: "With a code sent to their mobile" is the first choice.
  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'light') } catch {} })
  await page.setViewportSize({ width: 1366, height: 900 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
  await page.goto(`/students/${asha.id}`)
  await page.getByRole('button', { name: 'Create portal login for Lata Rao' }).click()
  const dialog = page.getByRole('dialog', { name: 'Portal login for Lata Rao' })
  await expect(dialog.getByLabel('With a code sent to their mobile')).toBeChecked()
  await expect(dialog.getByLabel('Sign-in email')).toHaveCount(0)
  await axe(page, 'create login, by phone')
  await dialog.getByRole('button', { name: 'Create login' }).click()
  await expect(dialog).toBeHidden()
  await expect(page.getByText(`A code sent to +91 ******${mobile.slice(-4)}`)).toBeVisible()
  await expect(page.getByRole('button', { name: 'Reset password for Lata Rao' })).toHaveCount(0)
  // Portal access for Asha, so the mother sees her child.
  const access = page.getByRole('switch', { name: 'Lata Rao can see Asha Rao' })
  await access.click()
  await expect(access).toHaveAttribute('aria-checked', 'true')

  // The parent, on her own phone: a browser of her own.
  const own = await browser.newContext({ viewport: { width: 390, height: 844 } })
  await own.addInitScript(() => { try { localStorage.setItem('efs-theme', 'light') } catch {} })
  page = await own.newPage()
  await page.goto('/portal/login?as=parent')
  await expect(page.getByRole('tab', { name: 'Phone number' })).toHaveAttribute('aria-selected', 'true')
  await axe(page, 'parent sign-in, phone')
  await page.getByLabel('Mobile number').fill(`0${mobile}`)
  await page.getByRole('button', { name: 'Send code' }).click()
  await expect(page.getByText(`We sent a 6-digit code to +91 ${mobile.slice(0, 5)} ${mobile.slice(5)}.`)).toBeVisible()
  const code = (await page.getByText(/^Your code is/).locator('span').innerText()).trim()
  expect(code).toMatch(/^\d{6}$/)
  await axe(page, 'parent sign-in, the code')

  // A wrong code first.
  await page.getByLabel('6-digit code').fill(code === '000000' ? '111111' : '000000')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('alert')).toContainText('That code is wrong or has expired')

  await page.getByLabel('6-digit code').fill(code)
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page).toHaveURL(/\/portal/)
  await expect(page).not.toHaveURL(/login/)
  await expect(page.getByText('Asha Rao').first()).toBeVisible()

  // Her menu: no email, and no password to change.
  await page.getByRole('button', { name: 'Account' }).click()
  await expect(page.getByText('Signs in with a code sent to your phone')).toBeVisible()
  await expect(page.getByRole('menuitem', { name: 'Change password' })).toHaveCount(0)
  await own.close()
})
