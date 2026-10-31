import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type Page } from '@playwright/test'

/**
 * The "You are offline" banner: it appears when the connection goes, reads
 * clearly in light and dark (it failed the contrast check when a full run
 * happened to lose the network, 2026-10-31), and goes when it comes back.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `offline+${run}@e2e.test`, password: 'Offline-Pass-2026' }

async function axe(page: Page, what: string) {
  await page.waitForTimeout(500)
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

test('the offline banner appears, reads clearly in light and dark, and goes again', async ({ page, context, request }) => {
  const registered = await request.post(`${API}/auth/register-school`, { data: {
    schoolName: `Offline School ${run}`, subdomain: `offline-${run}`,
    adminFirstName: 'Swati', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  } })
  expect(registered.ok(), await registered.text()).toBe(true)

  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'light') } catch {} })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
  // Everything on the page loaded first: going offline mid-load would stop the page itself loading.
  await page.waitForLoadState('networkidle')

  const banner = page.getByText('You are offline. Anything you save now will not reach the server.')
  await expect(banner).toHaveCount(0)
  await context.setOffline(true)
  await expect(banner).toBeVisible()
  await axe(page, 'offline banner, light')
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'dark'))
  await axe(page, 'offline banner, dark')

  await context.setOffline(false)
  await expect(banner).toHaveCount(0)
})
