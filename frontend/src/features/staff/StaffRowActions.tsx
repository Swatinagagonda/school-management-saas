import { KeyRound, Pencil } from 'lucide-react'
import { useState } from 'react'
import { resetStaffPassword } from '@/api/endpoints/staff'
import type { StaffSummary } from '@/api/types'
import { RowActions, type RowAction } from '@/components/data/RowActions'
import { useAuth } from '@/features/auth/AuthProvider'
import { TemporaryPasswordDialog } from '@/features/auth/TemporaryPasswordDialog'

/**
 * A staff row's actions, as on the students list: Edit as a button and, for
 * someone who can sign in, "More" with Reset password -- the same
 * temporary-password step as their profile. The row itself opens the
 * profile (the View button it replaced, Step C).
 */
export function StaffRowActions({ member }: { member: StaffSummary }) {
  const { can } = useAuth()
  const [resetting, setResetting] = useState(false)
  const name = member.fullName

  const actions: RowAction[] = []
  if (can('staff:update')) {
    actions.push({ label: 'Edit profile', short: 'Edit', accessibleName: `Edit ${name}`, tone: 'success',
      icon: <Pencil className="size-4" />, to: `/staff/${member.id}/edit`, pinned: true })
  }
  if (can('user:manage') && member.hasLogin) {
    actions.push({ label: 'Reset password', short: 'Reset password', accessibleName: `Reset password for ${name}`,
      tone: 'warning', icon: <KeyRound className="size-4" />, onSelect: () => setResetting(true) })
  }

  return (
    <>
      <RowActions name={name} actions={actions} steady />
      {resetting && (
        <TemporaryPasswordDialog
          name={name}
          onClose={() => setResetting(false)}
          onReset={(temporaryPassword) => resetStaffPassword(member.id, temporaryPassword)}
        />
      )}
    </>
  )
}
