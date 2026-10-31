/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * A school's own ID card design: the admin opens Administration -> ID card
 * design, is told the school has no logo, picks maroon and the logo top left,
 * previews on a student with a long name, saves, and sees who changed it. The
 * student's ID card then comes out maroon. Reset to default brings back navy.
 * The page passes the accessibility check in light and dark.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `design+${run}@e2e.test`, password: 'Design-Pass-2026' }

async function call<T>(api: APIRequestContext, path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api.post(API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

async function axe(page: Page, what: string) {
  for (const theme of ['light', 'dark']) {
    await page.evaluate((t) => document.documentElement.setAttribute('data-theme', t), theme)
    await page.waitForTimeout(500)
    const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
    expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), `${what}, ${theme}`).toEqual([])
  }
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'light'))
}

/** The colour of the band, read from a preview picture on the page. */
async function bandColour(page: Page, alt: string): Promise<string> {
  return page.getByRole('img', { name: alt }).evaluate((img: HTMLImageElement) => {
    const canvas = document.createElement('canvas')
    canvas.width = img.naturalWidth
    canvas.height = img.naturalHeight
    const g = canvas.getContext('2d')!
    g.drawImage(img, 0, 0)
    const [r, gr, b] = g.getImageData(12, 10, 1, 1).data
    return '#' + [r, gr, b].map((v) => v!.toString(16).padStart(2, '0')).join('').toUpperCase()
  })
}

test('the admin designs the school\'s ID cards, previews on a long name, saves, and resets', async ({ page, request }) => {
  test.setTimeout(150_000)
  await call(request, '/auth/register-school', undefined, {
    schoolName: `Design School ${run}`, subdomain: `design-${run}`,
    adminFirstName: 'Swati', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, '/academics/classes', t, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })
  const venkata = await call<{ id: string }>(request, '/students', t, {
    firstName: 'Venkata Subrahmanya', lastName: 'Lakshminarasimha', dateOfBirth: '2015-06-01', gender: 'MALE',
    admissionDate: '2026-04-01', sectionId: section.id, rollNumber: '7',
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone: '+919845800001', relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })

  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'light') } catch {} })
  await page.setViewportSize({ width: 1366, height: 900 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  // From the menu: Settings, then its ID card design tab.
  await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Settings' }).click()
  await page.getByRole('navigation', { name: 'Settings sections' }).getByRole('link', { name: 'ID card design' }).click()
  await expect(page.getByRole('heading', { name: 'ID card design' })).toBeVisible()
  await expect(page.getByTestId('last-changed')).toHaveText('Never changed: the default design, Classic navy.')
  await expect(page.getByText('Your school has no logo')).toBeVisible()
  await expect(page.getByRole('img', { name: 'ID card preview' })).toBeVisible()
  await axe(page, 'ID card design page')

  // Maroon, logo top left, on the long name.
  await page.getByRole('radio', { name: 'Maroon' }).click()
  await page.getByLabel('Top left').check()
  await page.getByLabel('Preview with a student').fill('Venkata')
  await page.getByRole('button', { name: /Venkata Subrahmanya Lakshminarasimha/ }).click()
  const preview = 'ID card preview for Venkata Subrahmanya Lakshminarasimha'
  await expect(page.getByRole('img', { name: preview })).toBeVisible()
  await expect.poll(() => bandColour(page, preview)).toBe('#7A1F2B')
  await page.getByRole('button', { name: 'Save changes' }).click()
  await expect(page.getByTestId('last-changed')).toContainText('Last changed by Swati Office on')

  // The student's card is maroon now.
  await page.goto(`/students/${venkata.id}`)
  await page.getByRole('button', { name: 'ID card', exact: true }).click()
  const card = 'ID card for Venkata Subrahmanya Lakshminarasimha'
  await expect(page.getByRole('img', { name: card })).toBeVisible()
  await expect.poll(() => bandColour(page, card)).toBe('#7A1F2B')
  await expect(page.getByRole('dialog').getByText('Your school has no logo')).toBeVisible()
  await page.getByRole('button', { name: 'Close', exact: true }).last().click()

  // Reset to default.
  await page.goto('/settings/id-card-design')
  await page.getByRole('button', { name: 'Reset to default' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Reset to default' }).click()
  await expect(page.getByText('Back to the default design: Classic navy.')).toBeVisible()
  await expect(page.getByRole('radio', { name: 'Navy' })).toHaveAttribute('aria-checked', 'true')
  await expect(page.getByLabel('Top right')).toBeChecked()
  await expect(page.getByTestId('last-changed')).toContainText('Last changed by Swati Office on')
})
