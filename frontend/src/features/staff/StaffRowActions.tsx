import { Eye, KeyRound, Pencil } from 'lucide-react'
import { useState } from 'react'
import { resetStaffPassword } from '@/api/endpoints/staff'
import type { StaffSummary } from '@/api/types'
import { RowActions, type RowAction } from '@/components/data/RowActions'
import { useAuth } from '@/features/auth/AuthProvider'
import { TemporaryPasswordDialog } from '@/features/auth/TemporaryPasswordDialog'
import { STUDENT_ACTIONS_ICONS_FROM, STUDENT_ACTIONS_LABELS_FROM } from '@/features/students/StudentRowActions'

/**
 * A staff row's actions, as on the students list: View, Edit profile and,
 * for someone who can sign in, Reset password -- the same temporary-password
 * step as their profile. Coloured buttons with words on a wide table, icons
 * on a medium one, the "⋯" menu on a narrow one.
 */
export function StaffRowActions({ member }: { member: StaffSummary }) {
  const { can } = useAuth()
  const [resetting, setResetting] = useState(false)
  const name = member.fullName

  const actions: RowAction[] = [
    { label: 'View profile', short: 'View', accessibleName: `View ${name}`, tone: 'brand',
      icon: <Eye className="size-4" />, to: `/staff/${member.id}` },
  ]
  if (can('staff:update')) {
    actions.push({ label: 'Edit profile', short: 'Edit', accessibleName: `Edit ${name}`, tone: 'success',
      icon: <Pencil className="size-4" />, to: `/staff/${member.id}/edit` })
  }
  if (can('user:manage') && member.hasLogin) {
    actions.push({ label: 'Reset password', short: 'Reset password', accessibleName: `Reset password for ${name}`,
      tone: 'warning', icon: <KeyRound className="size-4" />, onSelect: () => setResetting(true) })
  }

  return (
    <>
      <RowActions name={name} actions={actions}
        labelsFrom={STUDENT_ACTIONS_LABELS_FROM} iconsFrom={STUDENT_ACTIONS_ICONS_FROM} />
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
