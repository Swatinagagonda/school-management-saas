import { expect, test, type APIRequestContext } from '@playwright/test'

/**
 * STEP 2C-b: a parent pays a fee online by UPI, in test mode (the simulated
 * gateway, whose webhook is signed exactly as Razorpay's).
 *
 * The school admin enters test keys and turns online payments on. Asha's
 * mother opens Fees in the portal, presses Pay now, pays on the simulated UPI
 * page, and comes back to "Paid" with the receipt number -- known to the
 * server only from the signed webhook. The admin sees the Online receipt and
 * the recorded payment; a forged webhook is refused.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `online+${run}@e2e.test`, password: 'Online-Pass-2026' }
const mother = { email: `asha.mum+${run}@e2e.test`, password: 'First-Pass-2026' }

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

test('a parent pays a fee by UPI from the portal; the receipt comes from the signed webhook', async ({ page, request }) => {
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
  const period = `${now.getFullYear()}-${pad(now.getMonth() + 1)}`

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Online School ${run}`, subdomain: `online-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)

  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', token, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, token, { name: 'A', capacity: 40 })
  const asha = await call<{ id: string; guardians: { id: string }[] }>(request, 'post', '/students', token, {
    firstName: 'Asha', lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: today, sectionId: section.id,
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone: '+919845000701', relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const tuition = await call<{ id: string }>(request, 'post', '/fees/heads', token, {
    name: 'Tuition', code: 'TUITION', headType: 'RECURRING', defaultAmount: '1234.56', refundable: false, displayOrder: 0,
  })
  await call(request, 'post', '/fees/structures', token, {
    name: 'Grade 5 fees', classId: grade.id,
    items: [{ feeHeadId: tuition.id, amount: '1234.56', frequency: 'MONTHLY', dueDayOfMonth: 28 }],
  })
  await call(request, 'post', '/fees/invoices/generate', token, { billingPeriod: period, issueDate: today })

  // Lata's portal login, and her own password.
  const lata = asha.guardians[0]!.id
  await call(request, 'post', `/portal-accounts/guardians/${lata}`, token, {
    email: mother.email, initialPassword: mother.password, linkExistingAccount: false,
  })
  await call(request, 'put', `/portal-accounts/links/${asha.id}/${lata}`, token, { portalAccess: true })
  const first = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, mother)
  const ownPassword = 'Her-Own-Pass-2026'
  await call(request, 'post', '/auth/change-password', first.accessToken, { currentPassword: mother.password, newPassword: ownPassword })

  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))

  // ------------------------------------------- the admin turns it on
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
  await page.goto('/settings/online-payments')
  await expect(page.getByText(/simulated gateway: no money moves/)).toBeVisible()
  await page.getByLabel('Key id').fill('rzp_test_E2e123')
  await page.getByLabel('Key secret').fill('e2e-key-secret-4321')
  await page.getByLabel('Webhook secret').fill('e2e-webhook-secret')
  await page.getByRole('checkbox', { name: /Take fee payments online/ }).check()
  await page.getByRole('button', { name: 'Save' }).click()
  await expect(page.getByText('On — test mode')).toBeVisible()
  // The secret is not shown again.
  await expect(page.getByLabel('Key secret')).toHaveValue('')
  await expect(page.getByLabel('Key secret')).toHaveAttribute('placeholder', 'Set, ending 4321')
  const webhookUrl = (await page.getByText(/\/api\/v1\/public\/payments\/razorpay\/webhook\//).textContent())!.trim()

  // A forged webhook is refused.
  const forged = await request.post(webhookUrl, {
    data: { event: 'payment_link.paid', payload: {} },
    headers: { 'X-Razorpay-Signature': '0'.repeat(64) },
  })
  expect(forged.status()).toBe(400)

  // Sign out.
  await page.evaluate(() => localStorage.clear())

  // ------------------------------------------------ the mother pays
  await page.goto('/login')
  await page.getByLabel('Email').fill(mother.email)
  await page.getByLabel('Password').fill(ownPassword)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).toHaveURL(/\/portal/)
  await page.goto(`/portal/children/${asha.id}/invoices`)
  await page.getByRole('button', { name: /Pay ₹1,234.56 now/ }).click()

  await expect(page).toHaveURL(/\/pay\/[A-Za-z0-9_-]+$/)
  await expect(page.getByText('Asha R.')).toBeVisible()
  await expect(page.getByText('Test mode — no real money')).toBeVisible()
  await page.getByRole('button', { name: 'Pay ₹1,234.56 by UPI' }).click()

  await expect(page).toHaveURL(/\/simulated\/plink_sim_/)
  await expect(page.getByText('₹1,234.56')).toBeVisible()
  await page.getByRole('button', { name: 'Approve in UPI app (simulated)' }).click()

  await expect(page).toHaveURL(/returned=1/)
  const done = page.getByRole('status')
  await expect(done).toContainText('Paid')
  await expect(done).toContainText('₹1,234.56 received. Receipt RCP-')
  await expect(page.getByRole('button', { name: /by UPI/ })).toHaveCount(0)

  // ----------------------------------------------- the school's records
  const receipts = await call<{ content: { method: string; amount: string; receivedByName: string; referenceNumber: string }[] }>(
    request, 'get', '/finance/payments?page=0&size=10', token)
  expect(receipts.content).toHaveLength(1)
  expect(receipts.content[0]).toMatchObject({ method: 'ONLINE', amount: '1234.56', receivedByName: 'Online' })
  expect(receipts.content[0]!.referenceNumber).toMatch(/^UPI pay_sim_/)

  const online = await call<{ content: { status: string; confirmedBy: string; receiptNumber: string }[] }>(
    request, 'get', '/online-payments', token)
  expect(online.content).toHaveLength(1)
  expect(online.content[0]).toMatchObject({ status: 'RECORDED', confirmedBy: 'WEBHOOK' })

  const messages = await call<{ content: { alert: string; body: string }[] }>(request, 'get', '/messaging/messages?alert=PAYMENT_RECEIVED', token)
  expect(messages.content[0]!.body).toContain('we received Rs 1,234.56 for Asha Rao')

  expect(errors).toEqual([])
})
