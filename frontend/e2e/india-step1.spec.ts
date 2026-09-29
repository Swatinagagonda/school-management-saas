import { expect, type Page, test } from '@playwright/test'

/**
 * STEP 1 journey: a new Indian school from sign-up to its first fee receipt.
 *
 * Register → grading preset → class and section → fee heads and class fees →
 * admit two siblings (the second linked to the first's parent) → enrol →
 * generate invoices → collect a payment → see the receipt.
 */

const run = Date.now().toString(36)
const admin = {
  email: `principal+${run}@e2e.test`,
  password: 'Journey-Pass-2026',
}
const PARENT_PHONE = '+91 98450 12345'

async function signIn(page: Page) {
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
}

async function admit(page: Page, first: string, guardian: 'new' | 'link', placeIn?: { className: string; section: string }) {
  await page.goto('/students/new')
  await page.getByLabel(/^First name/).first().fill(first)
  await page.getByLabel(/^Last name/).first().fill('Rao')
  await page.getByLabel(/^Date of birth/).fill('2016-06-15')
  await page.locator('#gender').selectOption('FEMALE')
  await page.getByLabel(/^Admission date/).fill('2026-04-01')
  await page.getByLabel('Nationality').fill('Indian')
  await page.getByLabel('Religion').fill('Hindu')
  await page.getByLabel('Previous school').fill('Little Flower Nursery')
  if (placeIn) {
    // STEP 2B: admitted and placed in one step.
    await page.locator('#classId').selectOption({ label: placeIn.className })
    await page.locator('#sectionId').selectOption({ label: placeIn.section })
  }

  await page.getByRole('button', { name: 'Add guardian' }).click()
  const guardianCard = page.locator('div.rounded-md.border').filter({ hasText: 'Guardian 1' })
  await guardianCard.getByLabel(/^Phone/).fill(guardian === 'new' ? PARENT_PHONE : '098450-12345')

  if (guardian === 'link') {
    // Typed differently from the first time; still recognised.
    await expect(page.getByText('Already on file: Ravi Rao')).toBeVisible()
    await page.getByRole('button', { name: 'Same person' }).click()
    await expect(page.getByText('Linked to Ravi Rao, already on file')).toBeVisible()
  } else {
    await guardianCard.getByLabel(/^First name/).fill('Ravi')
    await guardianCard.getByLabel(/^Last name/).fill('Rao')
  }

  await page.getByRole('button', { name: 'Admit student' }).click()
  await expect(page).toHaveURL(/\/students\/[0-9a-f-]{36}$/)
}

test('a new school sets up fees, admits siblings and collects its first payment', async ({ page }) => {
  await test.step('register the school and sign in', async () => {
    await page.goto('/register')
    await page.getByLabel(/^School name/).fill(`Sunrise Public School ${run}`)
    await page.getByLabel(/^Subdomain/).fill(`sunrise-${run}`)
    await page.getByLabel(/^Your first name/).fill('Lakshmi')
    await page.getByLabel(/^Your last name/).fill('Iyer')
    await page.getByLabel(/^Your email/).fill(admin.email)
    await page.getByLabel(/^Password/).fill(admin.password)
    await page.getByRole('button', { name: 'Create school' }).click()
    await expect(page.getByText('School created')).toBeVisible()
    await signIn(page)
  })

  await test.step('new schools start in rupees and Indian time', async () => {
    await page.goto('/settings/school')
    await expect(page.getByLabel(/^Currency/)).toHaveValue('INR')
    await expect(page.getByLabel(/^Timezone/)).toHaveValue('Asia/Kolkata')
  })

  await test.step('apply the Karnataka State Board grading scale', async () => {
    await page.goto('/exams/grading')
    await expect(page.getByText('No grades yet')).toBeVisible()
    const karnataka = page.locator('div.rounded-lg.border').filter({ hasText: 'Karnataka State Board' })
    await karnataka.getByRole('button', { name: 'Use this scale' }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Use this scale' }).click()
    await expect(page.getByRole('cell', { name: 'A+', exact: true })).toBeVisible()
    await expect(page.getByRole('cell', { name: 'Not passed' }).first()).toBeVisible()
  })

  await test.step('create Class 5 with section A', async () => {
    await page.goto('/academics/classes')
    await page.getByRole('button', { name: 'Add class' }).first().click()
    const classForm = page.locator('form')
    await classForm.getByLabel(/^Name/).fill('Class 5')
    await classForm.getByLabel(/^Level/).fill('5')
    await classForm.getByRole('button', { name: 'Add class' }).click()
    await expect(page.getByText('Class 5').first()).toBeVisible()
    await page.getByRole('button', { name: 'Add section' }).first().click()
    const sectionForm = page.locator('form')
    await sectionForm.getByLabel(/^Name/).fill('A')
    await sectionForm.getByRole('button', { name: 'Add section' }).click()
    await expect(page.getByText('Section A')).toBeVisible()
    // Created without a capacity: it says so, rather than "undefined seats".
    await expect(page.getByText(/no capacity limit/)).toBeVisible()
    await expect(page.getByText(/undefined/)).toHaveCount(0)
  })

  await test.step('set up fee heads and what Class 5 pays', async () => {
    await page.goto('/fees/setup')
    await page.getByRole('button', { name: 'Add fee heads' }).click()
    await page.getByRole('button', { name: 'Add fee head' }).first().click()
    const dialog = page.getByRole('dialog')
    await dialog.getByLabel(/^Name/).fill('Tuition fee')
    await dialog.getByLabel(/^Code/).fill('TUITION')
    await dialog.getByLabel(/^Default amount/).fill('125000')
    await dialog.getByRole('button', { name: 'Save' }).click()
    await expect(page.getByRole('cell', { name: '₹1,25,000.00' })).toBeVisible()

    await page.getByRole('tab', { name: 'Class fees' }).click()
    await page.getByRole('button', { name: 'Set class fees' }).first().click()
    await dialog.locator('#structure-class').selectOption({ label: 'Class 5' })
    await dialog.getByRole('textbox', { name: /^Name/ }).fill('Class 5 fees 2026-27')
    await dialog.getByLabel('Fee head').selectOption({ label: 'Tuition fee' })
    await expect(dialog.getByRole('textbox', { name: /^Amount/ })).toHaveValue('125000.00')
    await dialog.getByRole('button', { name: 'Save' }).click()
    await expect(page.getByText('Class 5 fees 2026-27 · ₹1,25,000.00 a month')).toBeVisible()
  })

  await test.step('admit two siblings, linking the second to the parent on file', async () => {
    await admit(page, 'Asha', 'new', { className: 'Class 5', section: 'A' })
    // A doubled phone is refused before it reaches the server.
    await page.goto('/students/new')
    await page.getByRole('button', { name: 'Add guardian' }).click()
    await page.locator('div.rounded-md.border').filter({ hasText: 'Guardian 1' })
      .getByLabel(/^Phone/).fill('+91 98450 12345+91 98450 12345')
    await page.getByRole('button', { name: 'Admit student' }).click()
    await expect(page.getByText('Enter a valid phone number (7 to 15 digits)').first()).toBeVisible()
    await page.goBack()
    await page.goto('/students')
    await page.getByRole('link', { name: 'Asha Rao' }).first().click()
    await expect(page.getByText('Little Flower Nursery')).toBeVisible()
    await expect(page.getByText('Nationality')).toBeVisible()
    await expect(page.getByText('ID number')).toHaveCount(0)
    await admit(page, 'Diya', 'link')
    // One parent record, shared.
    await expect(page.getByText('Ravi Rao')).toBeVisible()
  })

  await test.step('editing a student keeps nationality and religion', async () => {
    await page.getByRole('button', { name: /^Edit/ }).first().click()
    await expect(page.getByLabel('Nationality')).toHaveValue('Indian')
    await page.getByLabel('Religion').fill('Hindu (updated)')
    await page.getByRole('button', { name: 'Save changes' }).click()
    await expect(page.getByText('Hindu (updated)')).toBeVisible()
    await expect(page.getByText('Indian', { exact: true })).toBeVisible()
  })

  await test.step('enrol Diya from the roster (Asha was placed on admission)', async () => {
    await page.goto('/academics/classes')
    await page.getByRole('link', { name: 'Roster' }).click()
    await expect(page.getByText('Asha Rao').first()).toBeVisible()
    for (const name of ['Diya Rao']) {
      const option = page.locator('#student option', { hasText: name })
      await page.locator('#student').selectOption(await option.getAttribute('value') ?? '')
      await page.getByRole('button', { name: 'Enrol', exact: true }).click()
      await expect(page.getByText(name).first()).toBeVisible()
    }
  })

  await test.step('STEP 2B: photo, and promotion into next session', async () => {
    // A photo on Asha's profile.
    await page.goto('/students')
    await page.getByRole('link', { name: 'Asha Rao' }).first().click()
    const png = Buffer.from(
      'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==',
      'base64',
    )
    await page.locator('#student-photo-file').setInputFiles({ name: 'asha.png', mimeType: 'image/png', buffer: png })
    await expect(page.getByText('Photo updated.')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Replace photo' })).toBeVisible()

    // Next year's session and class, then promote 5 A.
    await page.goto('/settings/sessions')
    await page.getByRole('button', { name: /Add session|New session/ }).first().click()
    const form = page.locator('form')
    await form.getByLabel(/^Name/).fill('2027-2028')
    await form.getByLabel(/^Start date/).fill('2027-04-01')
    await form.getByLabel(/^End date/).fill('2028-03-31')
    await form.getByRole('button', { name: /Save|Add|Create/ }).last().click()
    await expect(page.getByText('2027-2028')).toBeVisible()

    await page.goto('/academics/classes')
    await page.getByRole('button', { name: 'Add class' }).first().click()
    await page.locator('form').getByLabel(/^Name/).fill('Class 6')
    await page.locator('form').getByLabel(/^Level/).fill('6')
    await page.locator('form').getByRole('button', { name: 'Add class' }).click()
    await expect(page.getByText('Class 6').first()).toBeVisible()
    await page.getByRole('button', { name: 'Add section' }).last().click()
    await page.locator('form').getByLabel(/^Name/).fill('A')
    await page.locator('form').getByRole('button', { name: 'Add section' }).click()

    await page.getByRole('link', { name: 'Roster' }).first().click()
    await page.getByRole('button', { name: 'Promote to next session' }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog.getByLabel('Into session')).toHaveValue(/.+/)
    await expect(dialog.getByLabel('Class')).toHaveValue(/.+/)
    await dialog.getByRole('checkbox', { name: /Diya Rao/ }).uncheck()
    await dialog.getByRole('button', { name: 'Promote 1 student' }).click()
    await expect(dialog.getByText(/1 promoted to Class 6 - A, 2027-2028/)).toBeVisible()
    await dialog.getByRole('button', { name: 'Done' }).click()
  })

  await test.step('generate this month\'s invoices', async () => {
    await page.goto('/fees/invoices')
    await page.locator('#period').fill('2026-09')
    await page.getByRole('button', { name: 'Generate' }).click()
    await expect(page.getByText(/2 invoice\(s\) generated for 2026-09/)).toBeVisible()
    await expect(page.getByText('₹2,50,000.00').first()).toBeVisible()
  })

  await test.step('collect a part payment and see who received it', async () => {
    await page.goto('/fees')
    await page.locator('#search').fill('Asha')
    await page.getByRole('button', { name: /Asha Rao/ }).click()
    await page.locator('#amount').fill('50000')
    await page.getByRole('button', { name: 'Record payment' }).click()
    await expect(page.getByText(/received by Lakshmi Iyer/)).toBeVisible()
    await expect(page.getByText('₹50,000.00').first()).toBeVisible()

    await test.step('STEP 2A: search, filters, receipts and export', async () => {
      // Header search finds a child by the parent's phone, typed any way.
      await page.getByRole('combobox', { name: /search students/i }).fill('9845012345')
      await expect(page.getByRole('option', { name: /Diya Rao/ })).toBeVisible()
      await page.getByRole('option', { name: /Diya Rao/ }).click()
      await expect(page).toHaveURL(/\/students\/[0-9a-f-]{36}$/)

      // The shared filter bar narrows the student list to Class 5 A.
      await page.goto('/students')
      await page.getByLabel('Class', { exact: true }).selectOption({ label: 'Class 5' })
      await page.getByLabel('Section', { exact: true }).selectOption({ label: 'A' })
      await expect(page.getByText('Showing 1–2 of 2 students')).toBeVisible()

      // Receipts: today's payment, with who took it.
      await page.goto('/fees/receipts')
      const receipt = page.getByRole('row').filter({ hasText: 'Asha Rao' })
      await expect(receipt.getByRole('cell', { name: 'Lakshmi Iyer' })).toBeVisible()
      await expect(receipt.getByRole('cell', { name: '₹50,000.00' })).toBeVisible()

      // Export: a real CSV and a real .xlsx download.
      await page.getByRole('button', { name: 'Export' }).click()
      const [csv] = await Promise.all([page.waitForEvent('download'), page.getByRole('menuitem', { name: 'CSV' }).click()])
      expect(csv.suggestedFilename()).toMatch(/^receipts-.*\.csv$/)
      await page.getByRole('button', { name: 'Export' }).click()
      const [xlsx] = await Promise.all([page.waitForEvent('download'), page.getByRole('menuitem', { name: 'Excel' }).click()])
      expect(xlsx.suggestedFilename()).toMatch(/\.xlsx$/)
    })

    await page.goto('/fees/invoices')
    // The invoice table has a Paid column now; Asha's row shows the part payment.
    const ashaRow = page.getByRole('row').filter({ hasText: 'Asha Rao' })
    await expect(ashaRow.getByRole('cell', { name: '₹50,000.00' })).toBeVisible()
  })
})
