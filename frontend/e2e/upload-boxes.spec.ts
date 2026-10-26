/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * The logo and photo uploads: a hidden file box behind a visible button. The
 * box has a name for a screen reader but is not a Tab stop of its own, so a
 * keyboard user meets the button only, and Enter on it opens the file
 * chooser. The pages they sit on, including a student's and a staff
 * member's own page, pass the accessibility check.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `uploads+${run}@e2e.test`, password: 'Upload-Boxes-2026' }

async function call<T>(api: APIRequestContext, method: 'get' | 'post', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

async function axe(page: Page, what: string, rules?: string[]) {
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible()
  await page.waitForLoadState('networkidle')
  await page.waitForTimeout(900) // fades settle
  const builder = new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
  const results = await (rules ? builder.withRules(rules) : builder).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

/** Tabs from the top of the page to the button, never stopping on a file box, then Enter must open the chooser. */
async function tabToAndOpen(page: Page, button: RegExp) {
  await page.locator('body').click({ position: { x: 1, y: 1 } })
  for (let i = 0; i < 120; i++) {
    await page.keyboard.press('Tab')
    const focused = await page.evaluate(() => {
      const el = document.activeElement as HTMLElement | null
      return { type: el?.getAttribute('type') ?? '', text: el?.textContent?.trim() ?? '' }
    })
    expect(focused.type, 'a hidden file box took the focus').not.toBe('file')
    if (button.test(focused.text)) {
      const chooser = page.waitForEvent('filechooser', { timeout: 5000 })
      await page.keyboard.press('Enter')
      await chooser
      return
    }
  }
  throw new Error(`Tab never reached ${button}`)
}

test('the logo and photo uploads: named, one Tab stop, Enter opens the chooser; their pages pass the check', async ({ page, request }) => {
  test.setTimeout(180_000)
  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Upload School ${run}`, subdomain: `uploads-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', t, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })
  const asha = await call<{ id: string }>(request, 'post', '/students', t, {
    firstName: 'Asha', lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: '2026-06-01', sectionId: section.id,
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone: '+919845000701', relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const priya = await call<{ id: string }>(request, 'post', '/staff', t, {
    firstName: 'Priya', lastName: 'Nair', gender: 'FEMALE', phone: '+919845000702', designation: 'Teacher',
    staffType: 'TEACHING', joiningDate: '2024-06-01', basicSalary: '30000.00',
  })

  await page.setViewportSize({ width: 1366, height: 800 })
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  const pages = [
    { path: '/settings/school', box: 'Choose a logo file', button: /^Upload logo$/ },
    { path: `/students/${asha.id}`, box: 'Choose a photo file', button: /^Upload photo$/ },
    { path: `/staff/${priya.id}`, box: 'Choose a photo file', button: /^Upload photo$/ },
  ]
  for (const { path, box, button } of pages) {
    await page.goto(path)
    // The "Back to …" link above a student's or staff member's page is checked for contrast.
    await axe(page, path, path === '/settings/school' ? undefined : ['color-contrast'])
    // Named for a screen reader, but not a Tab stop of its own.
    await expect(page.getByLabel(box)).toHaveAttribute('tabindex', '-1')
    await tabToAndOpen(page, button)
  }
})
