import { IdCard, ReceiptText } from 'lucide-react'
import type { AuthenticatedUser } from '@/api/types'
import type { MenuItem } from '@/components/ui/Menu'

/**
 * A staff member's own salary slips and ID card in the account menu (owner,
 * 2026-11-18). Only for someone on the staff list: a parent or the Super
 * Admin has neither. The server only ever returns the signed-in person's own.
 */
export function myStaffItems(user: Pick<AuthenticatedUser, 'staffMember'> | null | undefined, onIdCard: () => void): MenuItem[] {
  if (!user?.staffMember) return []
  return [
    { kind: 'link', label: 'My salary slips', to: '/my/salary-slips', icon: <ReceiptText className="size-4" /> },
    { kind: 'button', label: 'My ID card', onSelect: onIdCard, icon: <IdCard className="size-4" /> },
  ]
}
