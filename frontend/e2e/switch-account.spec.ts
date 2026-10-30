/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * One device, two accounts: the school's office admin and its principal.
 * The admin's office login has no staff record, so no "My leave"; the
 * principal's has. "Switch account" lists the principal by name and role,
 * signs the admin out, and opens the principal's sign-in with the email
 * filled in, so only the password is typed.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `switch+${run}@e2e.test`, password: 'Switch-Admin-2026' }
const principal = { email: `usha.sw+${run}@e2e.test`, password: 'Own-Pass-2026x' }

async function call<T>(api: APIRequestContext, method: 'post', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

async function signIn(page: Page, email: string, password: string) {
  await page.goto('/login?as=staff')
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
}

test('the office admin has no My leave; Switch account opens the principal with the email filled in', async ({ page, request }) => {
  test.setTimeout(180_000)
  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Switch School ${run}`, subdomain: `switch-${run}`,
    adminFirstName: 'Swati', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  await call(request, 'post', '/staff', t, {
    firstName: 'Usha', lastName: 'Menon', gender: 'FEMALE', phone: '+919845500001', designation: 'Principal',
    staffType: 'TEACHING', joiningDate: '2024-06-01', basicSalary: '50000.00',
    login: { email: principal.email, initialPassword: 'First-Pass-2026', roleCode: 'PRINCIPAL' },
  })
  const first = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, { email: principal.email, password: 'First-Pass-2026' })
  await call(request, 'post', '/auth/change-password', first.accessToken, { currentPassword: 'First-Pass-2026', newPassword: principal.password })

  await page.setViewportSize({ width: 1366, height: 900 })

  // The principal signs in on this device once: a staff member, so My leave is there.
  await signIn(page, principal.email, principal.password)
  await expect(page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'My leave' })).toBeVisible()

  // Then the office admin, from the same device.
  await page.getByRole('button', { name: 'Account' }).click()
  await page.getByRole('menuitem', { name: 'Sign out' }).click()
  await signIn(page, admin.email, admin.password)
  await expect(page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'My leave' })).toHaveCount(0)

  // Switch account: the principal is offered by name and role.
  await page.getByRole('button', { name: 'Account' }).click()
  await page.getByRole('menuitem', { name: 'Switch account' }).click()
  const dialog = page.getByRole('dialog', { name: 'Switch account' })
  await expect(dialog).toContainText('Usha Menon')
  await expect(dialog).toContainText('Principal')
  await expect(dialog).not.toContainText('Swati Office')
  await page.waitForTimeout(300)
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`)).toEqual([])

  await dialog.getByRole('button', { name: /Usha Menon/ }).click()
  await expect(page).toHaveURL(/\/login\?as=staff&email=/)
  await expect(page.getByLabel('Email')).toHaveValue(principal.email)
  await expect(page.getByLabel('Password')).toBeFocused()
  await page.getByLabel('Password').fill(principal.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
  await expect(page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'My leave' })).toBeVisible()
})
