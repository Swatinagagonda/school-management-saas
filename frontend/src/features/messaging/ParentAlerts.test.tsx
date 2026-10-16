import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/messaging'
import type { GuardianResponse, MessageEntry, MessagingSettings, MessagingSummary, PageResponse } from '@/api/types'
import { GuardianAlertChoices } from '@/features/students/GuardianAlertChoices'
import { MessagesPage } from './MessagesPage'
import { ParentAlertsSettingsPage } from './ParentAlertsSettingsPage'

vi.mock('@/api/endpoints/messaging', () => ({
  fetchMessagingSettings: vi.fn(),
  updateMessagingSettings: vi.fn(),
  fetchMessages: vi.fn(),
  fetchMessagingSummary: vi.fn(),
  sendMessageAgain: vi.fn(),
  setGuardianAlerts: vi.fn(),
}))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))

const SETTINGS: MessagingSettings = {
  absenceEnabled: true, absenceRoute: 'WHATSAPP_THEN_SMS', feeRemindersEnabled: true, feeRoute: 'WHATSAPP_THEN_SMS',
  resultsEnabled: true, resultsRoute: 'WHATSAPP_THEN_SMS', reminderDaysBefore: 3, overdueRepeatDays: 7, overdueMax: 3,
  remindLateFeeExempt: false, quietFrom: '21:00:00', quietUntil: '08:00:00', dailyCap: 500, paymentReceiptsEnabled: true,
}

const SUMMARY: MessagingSummary = {
  testMode: true, smsProvider: 'test', whatsAppProvider: 'test', handedToday: 12, dailyCap: 500,
  capReached: false, thisMonth: 140, queued: 2,
}

function entry(over: Partial<MessageEntry> = {}): MessageEntry {
  return {
    id: 'm1', createdAt: '2026-10-06T03:00:00Z', alert: 'ABSENCE', studentName: 'Asha Rao', recipientName: 'Lata Rao',
    phone: '+91 ******0001', channel: 'SMS', status: 'TEST', detail: 'Test mode: nothing was sent',
    body: 'Dear parent, Asha Rao (Grade 5 - A) was marked absent on 6 Oct 2026.', attempts: 1,
    handedOverAt: '2026-10-06T03:00:30Z', canSendAgain: false, ...over,
  }
}

function page(rows: MessageEntry[]): PageResponse<MessageEntry> {
  return { content: rows, page: 0, size: 25, totalElements: rows.length, totalPages: 1, first: true, last: true }
}

function wrap(node: ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>{node}</MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(api.fetchMessagingSettings).mockResolvedValue(SETTINGS)
  vi.mocked(api.fetchMessagingSummary).mockResolvedValue(SUMMARY)
})

describe('Parent alert settings', () => {
  it('says test mode, and saves the changed settings with quiet hours as HH:MM', async () => {
    vi.mocked(api.updateMessagingSettings).mockImplementation(async (s) => s)
    const user = userEvent.setup()
    wrap(<ParentAlertsSettingsPage />)

    expect(await screen.findByText('Test mode')).toBeInTheDocument()
    expect(screen.getByText(/nothing is sent to any phone/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()

    await user.selectOptions(screen.getByLabelText('Fee reminders: channel'), 'SMS')
    const before = screen.getByLabelText('Days before the due date')
    await user.clear(before)
    await user.type(before, '5')
    await user.click(screen.getByRole('checkbox', { name: /Send overdue reminders to students exempt/ }))
    await user.click(screen.getByRole('checkbox', { name: /Results published/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(api.updateMessagingSettings).toHaveBeenCalledWith({
      ...SETTINGS, feeRoute: 'SMS', reminderDaysBefore: 5, remindLateFeeExempt: true, resultsEnabled: false,
      quietFrom: '21:00', quietUntil: '08:00',
    })
  })

  it('greys out the channel of an alert that is off', async () => {
    vi.mocked(api.fetchMessagingSettings).mockResolvedValue({ ...SETTINGS, absenceEnabled: false })
    wrap(<ParentAlertsSettingsPage />)
    expect(await screen.findByLabelText('Absence: channel')).toBeDisabled()
    expect(screen.getByLabelText('Results published: channel')).toBeEnabled()
  })
})

describe('Parent messages', () => {
  it('lists messages with the number masked, the status in words, and test mode said plainly', async () => {
    vi.mocked(api.fetchMessages).mockResolvedValue(page([entry()]))
    wrap(<MessagesPage />)

    const row = (await screen.findAllByRole('row')).find((r) => r.textContent?.includes('Lata Rao'))!
    expect(row).toHaveTextContent('Absence')
    expect(row).toHaveTextContent('Asha Rao')
    expect(row).toHaveTextContent('+91 ******0001 · SMS')
    expect(row).toHaveTextContent('Test — not sent')
    expect(within(row).queryByRole('button', { name: /Send again/ })).not.toBeInTheDocument()
    expect(screen.getByText('Test mode — nothing is sent to any phone')).toBeInTheDocument()
    expect(screen.getByText(/Today:/)).toHaveTextContent('Today: 12 of 500')
  })

  it('sends a skipped message again, and warns when the daily limit was reached', async () => {
    vi.mocked(api.fetchMessagingSummary).mockResolvedValue({ ...SUMMARY, capReached: true })
    vi.mocked(api.fetchMessages).mockResolvedValue(page([
      entry({ id: 'm2', status: 'SKIPPED', detail: 'Daily limit of 500 messages reached', canSendAgain: true }),
    ]))
    vi.mocked(api.sendMessageAgain).mockResolvedValue(entry({ id: 'm2', status: 'QUEUED' }))
    const user = userEvent.setup()
    wrap(<MessagesPage />)

    expect(await screen.findByRole('alert')).toHaveTextContent("Today's limit of 500 messages was reached")
    const row = (await screen.findAllByRole('row')).find((r) => r.textContent?.includes('Lata Rao'))!
    expect(row).toHaveTextContent('Not sent')
    expect(row).toHaveTextContent('Daily limit of 500 messages reached')
    await user.click(within(row).getByRole('button', { name: 'Send again to Lata Rao' }))
    expect(api.sendMessageAgain).toHaveBeenCalledWith('m2', expect.anything())
  })

  it('filters by status and alert', async () => {
    vi.mocked(api.fetchMessages).mockResolvedValue(page([entry()]))
    const user = userEvent.setup()
    wrap(<MessagesPage />)
    await screen.findAllByRole('row')
    await user.selectOptions(screen.getByLabelText('Status'), 'FAILED')
    await user.selectOptions(screen.getByLabelText('Alert'), 'FEE_OVERDUE')
    expect(api.fetchMessages).toHaveBeenLastCalledWith(0, expect.any(Number), { status: 'FAILED', alert: 'FEE_OVERDUE' })
  })
})

describe("A guardian's alert choices", () => {
  const LATA: GuardianResponse = {
    id: 'g1', firstName: 'Lata', lastName: 'Rao', fullName: 'Lata Rao', phone: '98450 00001', relationship: 'MOTHER',
    primary: true, emergencyContact: true, canPickup: true, alertsOptOut: false, whatsappAgreedOn: null,
  }

  it('records an agreement to WhatsApp, and an opt-out', async () => {
    vi.mocked(api.setGuardianAlerts).mockResolvedValue({} as never)
    const user = userEvent.setup()
    wrap(<GuardianAlertChoices studentId="s1" guardian={LATA} canEdit />)

    await user.click(screen.getByRole('checkbox', { name: 'Agreed to WhatsApp' }))
    expect(api.setGuardianAlerts).toHaveBeenLastCalledWith('s1', 'g1', { alertsOptOut: false, whatsappAgreed: true })
    await user.click(screen.getByRole('checkbox', { name: 'No SMS or WhatsApp alerts' }))
    expect(api.setGuardianAlerts).toHaveBeenLastCalledWith('s1', 'g1', { alertsOptOut: true, whatsappAgreed: false })
  })

  it('shows the choices as text to someone who cannot edit the student', () => {
    wrap(<GuardianAlertChoices studentId="s1" guardian={{ ...LATA, alertsOptOut: true, whatsappAgreedOn: '2026-10-06' }} canEdit={false} />)
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument()
    expect(screen.getByText(/Opted out of SMS and WhatsApp alerts · WhatsApp agreed/)).toBeInTheDocument()
  })
})
