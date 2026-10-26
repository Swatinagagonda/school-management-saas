/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * Dark mode, in a real browser: it follows the device until a choice is
 * made, the choice survives a reload, it is applied before the app loads,
 * the main screens pass the accessibility check in dark, and printed pages
 * stay light.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `dark+${run}@e2e.test`, password: 'Dark-Mode-Pass-2026' }

async function call<T>(api: APIRequestContext, method: 'get' | 'post', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

const theme = (page: Page) => page.evaluate(() => document.documentElement.getAttribute('data-theme'))

/** The sign-in artwork's sheet of paper: its colour, and how bright it is (0 black to 1 white). */
const artworkPaper = (page: Page) => page.getByTestId('auth-artwork').evaluate((aside) => {
  const paper = aside.querySelector('[data-illustration] > div') as HTMLElement
  const canvas = document.createElement('canvas').getContext('2d')!
  canvas.fillStyle = getComputedStyle(paper).backgroundColor
  canvas.fillRect(0, 0, 1, 1)
  const [r, g, b] = canvas.getImageData(0, 0, 1, 1).data
  return { color: `rgb(${r}, ${g}, ${b})`, brightness: (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255 }
})

async function axe(page: Page, what: string) {
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible()
  await page.waitForLoadState('networkidle')
  await page.waitForTimeout(900) // scroll-in fades and counters settle
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

test('a dark device gets dark at once; the button cycles and the choice survives a reload', async ({ page }) => {
  await page.emulateMedia({ colorScheme: 'dark' })
  await page.setViewportSize({ width: 1366, height: 800 })

  // Set before the app's own code runs: no white flash.
  await page.goto('/', { waitUntil: 'domcontentloaded' })
  expect(await theme(page)).toBe('dark')
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  expect(await page.evaluate(() => getComputedStyle(document.body).colorScheme)).toContain('dark')

  const toggle = page.getByTestId('theme-toggle').first()
  await expect(toggle).toHaveAccessibleName('Theme: Match device. Switch to Light')
  await toggle.click()
  expect(await theme(page)).toBe('light')
  await expect(page.getByRole('status').filter({ hasText: 'Light mode on' })).toBeAttached()
  await toggle.click()
  expect(await theme(page)).toBe('dark')

  await page.reload({ waitUntil: 'domcontentloaded' })
  expect(await theme(page)).toBe('dark')
  // A light device, but the stored choice still wins.
  await page.emulateMedia({ colorScheme: 'light' })
  await page.reload({ waitUntil: 'domcontentloaded' })
  expect(await theme(page)).toBe('dark')
})

test('the public pages and the main office screens pass the accessibility check in dark; print stays light', async ({ page, request }) => {
  test.setTimeout(240_000)
  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Dark School ${run}`, subdomain: `dark-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', t, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })
  const asha = await call<{ id: string }>(request, 'post', '/students', t, {
    firstName: 'Asha', lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: '2026-06-01', sectionId: section.id,
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone: '+919845000501', relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })

  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'dark') } catch {} })
  await page.setViewportSize({ width: 1366, height: 800 })
  for (const path of ['/', '/login?as=staff', '/privacy']) {
    await page.goto(path)
    expect(await theme(page)).toBe('dark')
    await axe(page, path)
  }

  // The sign-in artwork goes dark with the form beside it, on all three sign-in pages...
  for (const path of ['/login?as=staff', '/portal/login?as=parent', '/portal/login?as=student']) {
    await page.goto(path)
    await expect(page.getByTestId('auth-artwork')).toBeVisible()
    expect((await artworkPaper(page)).brightness, path).toBeLessThan(0.2)
  }
  // ...and in light it is the same off-white paper as before.
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'light'))
  expect((await artworkPaper(page)).color).toBe('rgb(244, 245, 248)')

  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
  for (const path of ['/', '/students', '/students/new']) {
    await page.goto(path)
    await axe(page, path)
  }

  // The page itself is dark...
  const surface = await page.evaluate(() => getComputedStyle(document.body).backgroundColor)
  // ...but a printed page keeps its light paper on screen.
  await page.goto(`/print/admission-form/${asha.id}`)
  await expect(page.getByText('Asha Rao').first()).toBeVisible()
  const paper = await page.getByText('Asha Rao').first().evaluate((el) => {
    let node: HTMLElement | null = el as HTMLElement
    while (node && getComputedStyle(node).backgroundColor === 'rgba(0, 0, 0, 0)') node = node.parentElement
    return node ? getComputedStyle(node).backgroundColor : ''
  })
  expect(paper).toBe('rgb(255, 255, 255)')
  expect(surface).not.toBe('rgb(255, 255, 255)')

  // On a phone the office's top bar is full: the theme button is in the menu
  // drawer instead, and nothing scrolls sideways.
  await page.setViewportSize({ width: 360, height: 780 })
  await page.goto('/')
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
  await expect(page.locator('header').getByTestId('theme-toggle')).toBeHidden()
  await page.getByRole('button', { name: 'Open navigation' }).click()
  await expect(page.getByRole('dialog').getByTestId('theme-toggle').or(page.getByTestId('theme-toggle').locator('visible=true')).first()).toBeVisible()
})

test('on a phone in dark, the portal-style header fits: the theme button sits beside the others', async ({ page }) => {
  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'dark') } catch {} })
  await page.setViewportSize({ width: 360, height: 780 })
  await page.goto('/')
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  const toggle = page.getByTestId('theme-toggle').first()
  const signIn = page.getByRole('button', { name: 'Sign in' })
  const [a, b] = [await toggle.boundingBox(), await signIn.boundingBox()]
  // Same row, not wrapped below.
  expect(Math.abs(a!.y + a!.height / 2 - (b!.y + b!.height / 2))).toBeLessThan(8)
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
})
