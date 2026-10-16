import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/** Menu groups fold on a long menu: open this one, as a person would, unless it is open already. */
async function openMenuGroup(page: Page, group: string) {
  const heading = page.getByRole('button', { name: group, exact: true }).locator('visible=true').first()
  if ((await heading.getAttribute('aria-expanded')) === 'false') await heading.click()
}

/**
 * STEP 2G-a: parent alerts by SMS and WhatsApp, in test mode.
 *
 * Grade 5 A: Asha, whose mother Lata is her primary guardian, and Ravi, whose
 * father's number is a landline. The office records that Lata agreed to
 * WhatsApp; the school's settings are changed and saved. Both children are
 * marked absent: Asha's alert goes by WhatsApp and the sender marks it
 * "Test — not sent" (nothing leaves the server); Ravi's is recorded as not
 * sent, with the reason, and cannot be sent again until the number is fixed.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `alerts+${run}@e2e.test`, password: 'Alerts-Pass-2026' }

async function call<T>(api: APIRequestContext, method: 'get' | 'post' | 'put', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, {
    data,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

const pad = (n: number) => String(n).padStart(2, '0')
const iso = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`

test('record WhatsApp agreement, change the settings, and see absence alerts in the message log', async ({ page, request }) => {
  const today = iso(new Date())

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Alerts School ${run}`, subdomain: `alerts-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)

  // Every day a school day, and guardians told about absences.
  await call(request, 'put', '/attendance/settings', token, {
    workingDays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'],
    minimumPercentage: '75.00', notifyGuardianOnAbsence: true, allowHolidayOverride: true,
  })

  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', token, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, token, { name: 'A', capacity: 40 })
  const admit = (firstName: string, parent: string, phone: string, relationship: string) =>
    call<{ id: string }>(request, 'post', '/students', token, {
      firstName, lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: today, sectionId: section.id,
      guardians: [{ firstName: parent, lastName: 'Rao', phone, relationship, primary: true, emergencyContact: true, canPickup: true }],
    })
  const asha = await admit('Asha', 'Lata', '98450 00301', 'MOTHER')
  const ravi = await admit('Ravi', 'Arun', '0821 234567', 'FATHER')

  // ------------------------------------------------------------ the screens
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  // The office records that Lata agreed to WhatsApp.
  await page.goto(`/students/${asha.id}`)
  const agree = page.getByRole('checkbox', { name: 'Agreed to WhatsApp' })
  await agree.check()
  await expect(page.getByRole('checkbox', { name: /^Agreed to WhatsApp on / })).toBeChecked()

  // Settings: test mode said plainly; no quiet hours for this test, a limit of 100.
  await openMenuGroup(page, 'Administration')
  await page.getByRole('link', { name: 'Parent alerts' }).click()
  await expect(page.getByRole('heading', { name: 'Parent alerts' })).toBeVisible()
  await expect(page.getByText('Test mode', { exact: true })).toBeVisible()
  await page.getByLabel('No messages from').fill('00:00')
  await page.getByLabel('Until').fill('00:00')
  await page.getByLabel('At most, messages a day').fill('100')
  await page.getByRole('button', { name: 'Save' }).click()
  await expect(page.getByText('Parent alert settings saved.')).toBeVisible()
  await page.reload()
  await expect(page.getByLabel('At most, messages a day')).toHaveValue('100')

  // Both marked absent.
  await call(request, 'post', '/attendance/mark', token, {
    sectionId: section.id, date: today, override: true,
    records: [asha, ravi].map((s) => ({ studentId: s.id, status: 'ABSENT' })),
  })

  // The log: Asha's by WhatsApp, sent by the sender (in test mode: not sent out);
  // Ravi's not sent, with the reason.
  await page.getByRole('link', { name: 'Message log' }).click()
  await expect(page.getByRole('heading', { name: 'Parent messages' })).toBeVisible()
  const lata = page.getByRole('row', { name: /Lata Rao/ })
  await expect(lata).toContainText('Absence')
  await expect(lata).toContainText('+91 ******0301 · WhatsApp')
  // The sender runs every minute; reload until it has been.
  await expect(async () => {
    await page.reload()
    await expect(page.getByRole('row', { name: /Lata Rao/ })).toContainText('Test — not sent', { timeout: 1000 })
  }).toPass({ timeout: 90_000, intervals: [3000] })

  const arun = page.getByRole('row', { name: /Arun Rao/ })
  await expect(arun).toContainText('Not sent')
  await expect(arun).toContainText('The phone number on file cannot take messages')
  await arun.getByRole('button', { name: 'Send again to Arun Rao' }).click()
  await expect(page.getByText(/This message still cannot be sent/)).toBeVisible()

  expect(errors).toEqual([])
})
