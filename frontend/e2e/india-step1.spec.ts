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
  // The whole school year in one journey: generous, because each step is a real round trip.
  test.setTimeout(300_000)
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
    // One parent record, shared. Looked for in the Guardians card only: the
    // portal-access panel names him too, once it has loaded.
    const guardians = page.getByRole('heading', { name: 'Guardians' }).locator('xpath=ancestor::div[contains(@class, "rounded-xl")][1]')
    await expect(guardians.getByText('Ravi Rao', { exact: true })).toBeVisible()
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
    await page.getByRole('link', { name: 'Class list' }).click()
    await expect(page.getByText('Asha Rao').first()).toBeVisible()
    // Folded since 2026-11-01; it lists only students in no class, which Diya is.
    await page.getByRole('button', { name: "Add a student who isn't in any class" }).click()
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

    await page.getByRole('link', { name: 'Class list' }).first().click()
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
    await expect(page.getByText(/2 invoice\(s\) generated for Sept 2026/)).toBeVisible()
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

  await test.step('STEP 2C: late fee, exemption, back-dated payment, receipt, voucher and daily sheet', async () => {
    // Last month's invoices for section A only, so they are already past due.
    await page.goto('/fees/invoices')
    await page.locator('#period').fill('2026-08')
    await page.locator('#issueDate').fill('2026-08-01')
    await page.locator('#class').selectOption({ label: 'Class 5' })
    await page.locator('#section').selectOption({ label: 'A' })
    await page.getByRole('button', { name: 'Generate' }).click()
    await expect(page.getByText(/2 invoice\(s\) generated for Aug 2026/)).toBeVisible()

    // Diya's family is exempt from late fees, through a concession with no discount.
    await page.goto('/fees/setup')
    await page.getByRole('tab', { name: 'Concessions' }).click()
    await page.getByRole('textbox', { name: /Find a student/ }).fill('Diya')
    await page.getByRole('button', { name: /Diya Rao/ }).click()
    await page.getByRole('button', { name: 'Add concession' }).click()
    await page.getByLabel('Kind').selectOption('FIXED')
    await page.getByRole('textbox', { name: /^Amount/ }).fill('0')
    await page.getByRole('textbox', { name: /^Reason/ }).fill('Staff child: no late fees')
    await page.getByRole('checkbox', { name: /Also exempt from late fee/ }).check()
    await page.getByRole('button', { name: 'Save concession' }).click()
    await expect(page.getByText('No late fee', { exact: true })).toBeVisible()

    // The rule, and the bank details for vouchers. Saving applies it at once.
    await page.getByRole('tab', { name: 'Late fee and bank' }).click()
    await page.getByLabel('How it works').selectOption('FIXED')
    await page.getByRole('textbox', { name: /^Amount/ }).fill('500')
    await page.getByRole('textbox', { name: /^Bank name/ }).fill('Canara Bank')
    await page.getByRole('textbox', { name: /^Account number/ }).fill('0123456789')
    await page.getByRole('textbox', { name: /^IFSC/ }).fill('cnrb0000123')
    await page.getByRole('textbox', { name: /^UPI ID/ }).fill('greenvalley@okicici')
    await expect(page.getByText('A late fee of ₹500.00 is added if paid after the due date.')).toBeVisible()
    await page.getByRole('button', { name: 'Save fee settings' }).click()
    await expect(page.getByText(/Fee settings saved/)).toBeVisible()

    // Asha's August invoice now carries the fine; Diya's does not.
    await page.goto('/fees/invoices')
    const ashaAugust = page.getByRole('row').filter({ hasText: 'Asha Rao' }).filter({ hasText: 'Aug 2026' })
    const diyaAugust = page.getByRole('row').filter({ hasText: 'Diya Rao' }).filter({ hasText: 'Aug 2026' })
    await expect(ashaAugust.getByRole('cell', { name: '₹500.00' })).toBeVisible()
    await expect(diyaAugust.getByRole('cell', { name: '₹500.00' })).toHaveCount(0)

    // The voucher prints three copies with the bank details, in a new tab.
    const [voucher] = await Promise.all([
      page.waitForEvent('popup'),
      ashaAugust.getByRole('link', { name: /Print voucher/ }).click(),
    ])
    await expect(voucher.getByRole('region', { name: 'Bank copy' })).toBeVisible()
    await expect(voucher.getByText('CNRB0000123').first()).toBeVisible()
    await expect(voucher.getByText('Late fee').first()).toBeVisible()
    await voucher.close()

    // A payment received yesterday, entered today.
    const yesterday = new Date(Date.now() - 86_400_000)
    const pad = (n: number) => String(n).padStart(2, '0')
    const dayBefore = `${yesterday.getFullYear()}-${pad(yesterday.getMonth() + 1)}-${pad(yesterday.getDate())}`
    await page.goto('/fees')
    await page.locator('#search').fill('Diya')
    await page.getByRole('button', { name: /Diya Rao/ }).click()
    await page.locator('#amount').fill('1000')
    await page.locator('#paymentDate').fill(dayBefore)
    await page.getByRole('button', { name: 'Record payment' }).click()
    const [receipt] = await Promise.all([
      page.waitForEvent('popup'),
      page.getByRole('status').getByRole('link', { name: 'Print receipt' }).click(),
    ])
    const parentCopy = receipt.getByRole('region', { name: 'Parent copy' })
    await expect(parentCopy.getByText('Rupees One Thousand Only')).toBeVisible()
    await expect(parentCopy.getByText(dayBefore.split('-').reverse().join('/'))).toBeVisible()
    await expect(receipt.getByRole('region', { name: 'School copy' })).toBeVisible()
    await receipt.close()

    // Today's sheet: Lakshmi took Asha's ₹50,000; the back-dated ₹1,000 belongs to yesterday.
    await page.goto('/fees/daily')
    const lakshmi = page.getByRole('row', { name: /Lakshmi Iyer/ })
    await expect(lakshmi.getByRole('cell').last()).toHaveText('₹50,000.00')
    await page.getByLabel('Date').fill(dayBefore)
    await expect(page.getByRole('row', { name: /Lakshmi Iyer/ }).getByRole('cell').last()).toHaveText('₹1,000.00')

    // A one-off waiver clears Asha's fine, with a reason.
    await page.goto('/fees/invoices')
    await ashaAugust.getByRole('button', { name: 'Waive late fee' }).click()
    await page.getByRole('dialog').getByLabel('Reason').fill('Family emergency in August')
    await page.getByRole('dialog').getByRole('button', { name: 'Waive late fee' }).click()
    await expect(ashaAugust.getByRole('button', { name: 'Waive late fee' })).toHaveCount(0)
    await expect(ashaAugust.getByRole('cell', { name: '₹500.00' })).toHaveCount(0)
  })
})
