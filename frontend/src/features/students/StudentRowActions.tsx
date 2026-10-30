import { useQuery } from '@tanstack/react-query'
import { Eye, IdCard, KeyRound, Pencil } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchPortalAccounts, resetPortalPassword, type PortalOwner } from '@/api/endpoints/portalAccounts'
import type { PortalAccountView, StudentSummary } from '@/api/types'
import { RowActions, type RowAction } from '@/components/data/RowActions'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { TemporaryPasswordDialog } from '@/features/auth/TemporaryPasswordDialog'
import { IdCardPreviewDialog } from './IdCards'

/**
 * Table widths (px) at which the Students list has room for its actions as
 * buttons with words, or as icons; narrower, they go in the "⋯" menu.
 * Measured with four actions (View, Edit, ID card, Reset password): words
 * need a table of 1165 px (a window of about 1490 px beside the sidebar),
 * icons 704 px; each with a little to spare.
 */
export const STUDENT_ACTIONS_LABELS_FROM = 1175
export const STUDENT_ACTIONS_ICONS_FROM = 715

/**
 * The actions at the end of a student's row: view, edit, the ID card, and
 * reset a portal password. Each only for a role that may do it; the server checks again.
 */
export function StudentRowActions({ student }: { student: StudentSummary }) {
  const { can } = useAuth()
  const [resetting, setResetting] = useState(false)
  const [idCard, setIdCard] = useState(false)
  const name = student.fullName

  const actions: RowAction[] = [
    { label: 'View profile', short: 'View', accessibleName: `View ${name}`, tone: 'brand',
      icon: <Eye className="size-4" />, to: `/students/${student.id}` },
  ]
  if (can('student:update')) {
    actions.push({ label: 'Edit', short: 'Edit', accessibleName: `Edit ${name}`, tone: 'success',
      icon: <Pencil className="size-4" />, to: `/students/${student.id}/edit` })
  }
  // Only a child studying here now gets a card.
  if (student.status === 'ACTIVE') {
    actions.push({ label: 'ID card', short: 'ID card', accessibleName: `ID card for ${name}`, tone: 'brand',
      icon: <IdCard className="size-4" />, onSelect: () => setIdCard(true) })
  }
  if (can('portal:manage')) {
    actions.push({ label: 'Reset portal password', short: 'Reset password', accessibleName: `Reset portal password for ${name}`,
      tone: 'warning', icon: <KeyRound className="size-4" />, onSelect: () => setResetting(true) })
  }

  return (
    <>
      <RowActions name={name} actions={actions}
        labelsFrom={STUDENT_ACTIONS_LABELS_FROM} iconsFrom={STUDENT_ACTIONS_ICONS_FROM} />
      {resetting && <PortalResetDialog student={student} onClose={() => setResetting(false)} />}
      {idCard && (
        <IdCardPreviewDialog target={{ kind: 'student', id: student.id, name }} onClose={() => setIdCard(false)} />
      )}
    </>
  )
}

/** A login that can be reset: it exists and has not been revoked. */
interface Login {
  owner: PortalOwner
  name: string
  who: string
  account: PortalAccountView
}

/**
 * The portal logins linked to one student -- their own and each parent's --
 * each with a reset. Picking one opens the same temporary-password step the
 * student's profile uses.
 */
function PortalResetDialog({ student, onClose }: { student: StudentSummary; onClose: () => void }) {
  const [chosen, setChosen] = useState<Login | null>(null)
  const query = useQuery({
    queryKey: ['portal-accounts', student.id],
    queryFn: () => fetchPortalAccounts(student.id),
  })

  if (chosen) {
    return (
      <TemporaryPasswordDialog
        name={chosen.name}
        onClose={onClose}
        onReset={async (temporaryPassword) => {
          await resetPortalPassword(chosen.owner, temporaryPassword)
          void query.refetch()
        }}
      />
    )
  }

  const data = query.data
  const logins: Login[] = []
  const revoked: string[] = []
  if (data?.account) {
    if (data.account.enabled) {
      logins.push({ owner: { kind: 'student', id: data.studentId }, name: data.studentName, who: 'Student', account: data.account })
    } else revoked.push(data.studentName)
  }
  for (const g of data?.guardians ?? []) {
    if (!g.account) continue
    if (g.account.enabled) {
      logins.push({
        owner: { kind: 'guardian', id: g.guardianId },
        name: g.fullName,
        who: g.relationship.charAt(0) + g.relationship.slice(1).toLowerCase(),
        account: g.account,
      })
    } else revoked.push(g.fullName)
  }

  return (
    <Modal open onClose={onClose} title="Reset a portal password" description={student.fullName} size="sm">
      {query.isPending ? (
        <div className="space-y-2" role="status" aria-label="Loading">
          <Skeleton className="h-12 w-full" />
          <Skeleton className="h-12 w-full" />
        </div>
      ) : query.isError ? (
        <ErrorState
          message={query.error instanceof ApiError ? query.error.message : 'The logins could not be loaded.'}
          onRetry={() => void query.refetch()}
        />
      ) : logins.length === 0 ? (
        <div className="text-sm text-ink-600">
          <p className="font-medium text-ink-900">No portal logins yet</p>
          <p className="mt-1">
            {revoked.length > 0
              ? `${revoked.join(' and ')} had a login that was revoked. `
              : 'Neither this student nor their parents can sign in to the portal yet. '}
            Logins are created and reinstated on the{' '}
            <Link to={`/students/${student.id}`} className="font-medium text-brand-700 hover:text-brand-800" onClick={onClose}>
              student's profile
            </Link>
            .
          </p>
        </div>
      ) : (
        <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200">
          {logins.map((login) => (
            <li key={`${login.owner.kind}-${login.owner.id}`} className="flex items-center gap-3 px-3 py-2.5">
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-medium text-ink-900">
                  {login.name} <span className="font-normal text-ink-500">· {login.who}</span>
                </p>
                <p className="truncate text-xs text-ink-500">
                  {login.account.email ?? `Signs in with a code sent to ${login.account.phoneOnly ?? 'their mobile'}`}
                </p>
              </div>
              {/* A phone-only login has no password to reset: its owner asks for a new code. */}
              {login.account.email ? (
                <Button size="sm" variant="secondary" onClick={() => setChosen(login)} aria-label={`Reset password for ${login.name}`}>
                  Reset
                </Button>
              ) : (
                <span className="shrink-0 text-xs text-ink-500">No password</span>
              )}
            </li>
          ))}
        </ul>
      )}
    </Modal>
  )
}
