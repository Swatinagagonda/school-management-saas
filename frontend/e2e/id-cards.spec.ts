/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Download, type Page } from '@playwright/test'
import fs from 'node:fs'

/**
 * Student ID cards: the office uploads the principal's signature on the
 * School profile; "ID card" on a student's page opens a preview of that
 * child's card with Print and Download PDF; "ID cards" on the Students list
 * does the same for a whole section. The downloads are real PDF files. A child who has left has no ID card button. The pages
 * pass the accessibility check in light and dark.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `idcards+${run}@e2e.test`, password: 'Id-Cards-Pass-2026' }

async function call<T>(api: APIRequestContext, path: string, token?: string, data?: unknown, method: 'post' | 'patch' = 'post'): Promise<T> {
  const response = await api[method](API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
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
  const path = await download.path()
  const bytes = fs.readFileSync(path)
  expect(bytes.subarray(0, 5).toString()).toBe('%PDF-')
  expect(bytes.length).toBeGreaterThan(5_000)
}

async function bothThemes(page: Page, what: string) {
  await axe(page, `${what}, light`)
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'dark'))
  await axe(page, `${what}, dark`)
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'light'))
}

test('ID cards: one child from their page, a whole section from the list, as PDF files', async ({ page, request }) => {
  test.setTimeout(150_000)
  await call(request, '/auth/register-school', undefined, {
    schoolName: `Card School ${run}`, subdomain: `cards-${run}`,
    adminFirstName: 'Swati', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, '/academics/classes', t, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40 })
  const admit = (firstName: string, roll: string, phone: string) => call<{ id: string }>(request, '/students', t, {
    firstName, lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: '2026-04-01',
    sectionId: section.id, rollNumber: roll, bloodGroup: 'B+',
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone, relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const asha = await admit('Asha', '1', '+919845700001')
  await admit('Tara', '2', '+919845700002')
  const gone = await admit('Gita', '3', '+919845700003')
  await call(request, `/students/${gone.id}/status`, t, { status: 'WITHDRAWN', reason: 'Moved away' }, 'patch')

  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'light') } catch {} })
  await page.setViewportSize({ width: 1366, height: 900 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  // The principal's signature, on the School profile.
  await page.goto('/settings/school')
  await expect(page.getByLabel('No signature yet')).toBeVisible()
  await page.getByLabel('Choose a signature file').setInputFiles({
    name: 'signature.png', mimeType: 'image/png',
    buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64'),
  })
  await expect(page.getByText('Signature updated. It prints on every ID card.')).toBeVisible()
  await expect(page.getByRole('img', { name: "Principal's signature" })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Replace signature' })).toBeVisible()
  await bothThemes(page, 'school profile with the signature')

  // One child, from their page: the preview first, then Print and Download PDF.
  await page.goto(`/students/${asha.id}`)
  await page.getByRole('button', { name: 'ID card', exact: true }).click()
  const preview = page.getByRole('dialog', { name: 'ID card for Asha Rao' })
  const picture = preview.getByRole('img', { name: 'ID card for Asha Rao' })
  await expect(picture).toBeVisible()
  // Standing up, as it prints.
  const size = await picture.evaluate((img: HTMLImageElement) => ({ w: img.naturalWidth, h: img.naturalHeight }))
  expect(size.h / size.w).toBeGreaterThan(1.5)
  await bothThemes(page, 'the ID card preview')
  // Print hands the PDF to the browser's print window (a hidden frame holding it).
  await preview.getByRole('button', { name: 'Print' }).click()
  await expect(page.locator('iframe[data-print-pdf]')).toHaveCount(1)
  const one = page.waitForEvent('download')
  await preview.getByRole('button', { name: 'Download PDF' }).click()
  const card = await one
  expect(card.suggestedFilename()).toMatch(/^id-card-.+\.pdf$/)
  await isPdf(card)
  await expect(page.getByText("Asha Rao's ID card is in your downloads.")).toBeVisible()
  await preview.getByRole('button', { name: 'Close', exact: true }).last().click()
  await expect(preview).toBeHidden()

  // A child who has left: no button.
  await page.goto(`/students/${gone.id}`)
  await expect(page.getByRole('heading', { name: 'Gita Rao' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'ID card', exact: true })).toHaveCount(0)

  // A whole section, from the list: choose it, see the first page, download.
  await page.goto('/students')
  await page.getByRole('button', { name: 'ID cards' }).click()
  const choose = page.getByRole('dialog', { name: 'ID cards for a section' })
  await choose.getByLabel('Class').selectOption({ label: 'Grade 5' })
  await choose.getByLabel('Section').selectOption({ label: 'A' })
  await bothThemes(page, 'students list with the section ID cards window')
  await choose.getByRole('button', { name: 'Show cards' }).click()
  const sheet = page.getByRole('dialog', { name: 'ID cards for Grade 5 A' })
  await expect(sheet.getByRole('img', { name: 'First page of the ID cards for Grade 5 A' })).toBeVisible()
  await expect(sheet).toContainText('2 cards on 1 A4 page.')
  const all = page.waitForEvent('download')
  await sheet.getByRole('button', { name: 'Download PDF' }).click()
  const cards = await all
  expect(cards.suggestedFilename()).toBe('id-cards-Grade-5-A.pdf')
  await isPdf(cards)
  await expect(page.getByText('ID cards for Grade 5 A are in your downloads.')).toBeVisible()
})
