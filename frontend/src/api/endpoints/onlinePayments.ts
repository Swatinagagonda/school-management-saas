import { apiClient } from '../client'
import type {
  OnlinePaymentEntry,
  OnlinePaymentSettings,
  OnlinePaymentStatus,
  PageResponse,
  PayPage,
  UpdateOnlinePaymentSettings,
} from '../types'

/* Online fee payment by UPI (STEP 2C-b). */

// ---- The public pay page: no sign-in.

export async function fetchPayPage(token: string): Promise<PayPage> {
  const { data } = await apiClient.get<PayPage>(`/public/pay/${encodeURIComponent(token)}`)
  return data
}

/** Where to send the parent to pay the balance now. */
export async function startPayment(token: string): Promise<{ redirectUrl: string }> {
  const { data } = await apiClient.post<{ redirectUrl: string }>(`/public/pay/${encodeURIComponent(token)}/start`)
  return data
}

export async function fetchSimulatedAmount(token: string, linkId: string): Promise<{ amount: string }> {
  const { data } = await apiClient.get<{ amount: string }>(
    `/public/pay/${encodeURIComponent(token)}/simulated/${encodeURIComponent(linkId)}`,
  )
  return data
}

export async function paySimulated(token: string, linkId: string): Promise<{ outcome: string }> {
  const { data } = await apiClient.post<{ outcome: string }>(
    `/public/pay/${encodeURIComponent(token)}/simulated/${encodeURIComponent(linkId)}/pay`,
  )
  return data
}

// ---- The school: payment_gateway:manage.

export async function fetchOnlinePaymentSettings(): Promise<OnlinePaymentSettings> {
  const { data } = await apiClient.get<OnlinePaymentSettings>('/online-payments/settings')
  return data
}

export async function updateOnlinePaymentSettings(request: UpdateOnlinePaymentSettings): Promise<OnlinePaymentSettings> {
  const { data } = await apiClient.put<OnlinePaymentSettings>('/online-payments/settings', request)
  return data
}

export async function checkOnlinePaymentKeys(): Promise<{ message: string }> {
  const { data } = await apiClient.post<{ message: string }>('/online-payments/settings/check')
  return data
}

export async function fetchOnlinePayments(
  page: number,
  size: number,
  status?: OnlinePaymentStatus,
): Promise<PageResponse<OnlinePaymentEntry>> {
  const { data } = await apiClient.get<PageResponse<OnlinePaymentEntry>>('/online-payments', {
    params: { page, size, ...(status ? { status } : {}) },
  })
  return data
}

export async function markRefunded(id: string, note: string): Promise<OnlinePaymentEntry> {
  const { data } = await apiClient.post<OnlinePaymentEntry>(`/online-payments/${id}/refunded`, { note })
  return data
}

// ---- The parent portal.

export async function fetchPortalPayAvailable(): Promise<{ enabled: boolean }> {
  const { data } = await apiClient.get<{ enabled: boolean }>('/portal/online-payments')
  return data
}

export async function fetchPortalPayLink(childId: string, invoiceId: string): Promise<{ url: string }> {
  const { data } = await apiClient.post<{ url: string }>(`/portal/children/${childId}/invoices/${invoiceId}/pay`)
  return data
}
