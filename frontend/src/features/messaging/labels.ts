import type { AlertRoute, MessageChannel, OutboxStatus, ParentAlert } from '@/api/types'
import type { BadgeTone } from '@/components/ui/Badge'

/* How the parent alert screens word the server's values. */

export const ALERT_LABELS: Record<ParentAlert, string> = {
  ABSENCE: 'Absence',
  FEE_DUE_SOON: 'Fee due soon',
  FEE_OVERDUE: 'Fee overdue',
  RESULTS_PUBLISHED: 'Results published',
  PAYMENT_RECEIVED: 'Payment received',
  HOMEWORK: 'Homework',
}

export const ROUTE_LABELS: Record<AlertRoute, string> = {
  WHATSAPP_THEN_SMS: 'WhatsApp, else SMS',
  SMS: 'SMS only',
  WHATSAPP: 'WhatsApp only',
}

export const CHANNEL_LABELS: Record<MessageChannel, string> = {
  SMS: 'SMS',
  WHATSAPP: 'WhatsApp',
}

export const STATUS_LABELS: Record<OutboxStatus, string> = {
  QUEUED: 'Waiting',
  SENDING: 'Sending',
  SENT: 'Sent',
  TEST: 'Test — not sent',
  FAILED: 'Failed',
  SKIPPED: 'Not sent',
}

export const STATUS_TONES: Record<OutboxStatus, BadgeTone> = {
  QUEUED: 'neutral',
  SENDING: 'info',
  SENT: 'success',
  TEST: 'info',
  FAILED: 'danger',
  SKIPPED: 'warning',
}
