import { apiClient } from '../client'
import type {
  Enquiry,
  EnquiryCounts,
  EnquiryRequest,
  EnquiryStatus,
  EnquiryStatusRequest,
  PageResponse,
} from '../types'

export interface EnquiryFilters {
  search?: string
  status?: EnquiryStatus
  classId?: string
  /** Only those still being followed up: booked visits first, soonest first, then newest. */
  open?: boolean
  page?: number
  size?: number
}

/** Newest first. */
export async function fetchEnquiries(filters: EnquiryFilters = {}): Promise<PageResponse<Enquiry>> {
  const params = Object.fromEntries(Object.entries(filters).filter(([, v]) => v !== undefined && v !== ''))
  const { data } = await apiClient.get<PageResponse<Enquiry>>('/enquiries', { params })
  return data
}

export async function fetchEnquiryCounts(): Promise<EnquiryCounts> {
  const { data } = await apiClient.get<EnquiryCounts>('/enquiries/counts')
  return data
}

export async function fetchEnquiry(id: string): Promise<Enquiry> {
  const { data } = await apiClient.get<Enquiry>(`/enquiries/${id}`)
  return data
}

export async function createEnquiry(payload: EnquiryRequest): Promise<Enquiry> {
  const { data } = await apiClient.post<Enquiry>('/enquiries', payload)
  return data
}

export async function updateEnquiry(id: string, payload: EnquiryRequest): Promise<Enquiry> {
  const { data } = await apiClient.put<Enquiry>(`/enquiries/${id}`, payload)
  return data
}

export async function changeEnquiryStatus(id: string, payload: EnquiryStatusRequest): Promise<Enquiry> {
  const { data } = await apiClient.post<Enquiry>(`/enquiries/${id}/status`, payload)
  return data
}
