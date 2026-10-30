/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * Text contrast in light mode, the default most schools will see: the
 * dashboard and the office pages whose small grey and blue text used to
 * fall below WCAG AA (4.5:1), with the breadcrumb on each of them. Dark mode
 * has its own scan in dark-mode.spec.ts.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `contrast+${run}@e2e.test`, password: 'Contrast-Pass-2026' }

async function call<T>(api: APIRequestContext, method: 'get' | 'post', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

async function axe(page: Page, what: string) {
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible()
  await page.waitForLoadState('networkidle')
  await page.waitForTimeout(900) // fades and counters settle
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

test('the dashboard and the office pages pass the accessibility check in light', async ({ page, request }) => {
  test.setTimeout(240_000)
  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Contrast School ${run}`, subdomain: `contrast-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', t, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })
  // A pupil with no optional details, so the list shows its grey "Not recorded" lines.
  await call(request, 'post', '/students', t, {
    firstName: 'Asha', lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: '2026-06-01', sectionId: section.id,
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone: '+919845000601', relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })

  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'light') } catch {} })
  await page.setViewportSize({ width: 1366, height: 800 })
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  for (const path of ['/', '/students', '/academics/classes', '/attendance/register', '/fees/daily', '/reports', '/notices/manage', '/staff/new']) {
    await page.goto(path)
    await axe(page, path)
  }
})

test('the parent and student sign-in buttons are readable in light and dark', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 800 })
  for (const mode of ['light', 'dark']) {
    await page.addInitScript((m) => { try { localStorage.setItem('efs-theme', m) } catch {} }, mode)
    for (const as of ['parent', 'student']) {
      await page.goto(`/portal/login?as=${as}`)
      // Two ways in, each with its own button in the portal's colour.
      await expect(page.getByRole('button', { name: 'Send code' })).toBeVisible()
      await axe(page, `${as} sign-in by phone, ${mode}`)
      await page.getByRole('tab', { name: 'Email and password' }).click()
      await expect(page.getByRole('button', { name: 'Sign in to the portal' })).toBeVisible()
      await axe(page, `${as} sign-in by email, ${mode}`)
    }
  }
})
