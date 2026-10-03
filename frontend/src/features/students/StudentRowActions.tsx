import { useQuery } from '@tanstack/react-query'
import { Eye, KeyRound, MoreHorizontal, Pencil } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchPortalAccounts, resetPortalPassword, type PortalOwner } from '@/api/endpoints/portalAccounts'
import type { PortalAccountView, StudentSummary } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Menu, type MenuItem } from '@/components/ui/Menu'
import { Modal } from '@/components/ui/Modal'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { TemporaryPasswordDialog } from '@/features/auth/TemporaryPasswordDialog'

/**
 * The "⋯" at the end of a student's row: view, edit, and reset a portal
 * password. Each item only for a role that may do it; the server checks again.
 */
export function StudentRowActions({ student }: { student: StudentSummary }) {
  const { can } = useAuth()
  const [resetting, setResetting] = useState(false)

  const items: MenuItem[] = [
    { kind: 'link', label: 'View profile', to: `/students/${student.id}`, icon: <Eye className="size-4" /> },
  ]
  if (can('student:update')) {
    items.push({ kind: 'link', label: 'Edit', to: `/students/${student.id}/edit`, icon: <Pencil className="size-4" /> })
  }
  if (can('portal:manage')) {
    items.push({
      kind: 'button',
      label: 'Reset portal password',
      onSelect: () => setResetting(true),
      icon: <KeyRound className="size-4" />,
    })
  }

  return (
    <>
      <Menu
        label={`Actions for ${student.fullName}`}
        floating
        trigger={<MoreHorizontal className="size-4" aria-hidden="true" />}
        triggerClassName="inline-flex size-8 items-center justify-center rounded-lg text-ink-500 transition-colors hover:bg-ink-100 hover:text-ink-800"
        items={items}
      />
      {resetting && <PortalResetDialog student={student} onClose={() => setResetting(false)} />}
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
                <p className="truncate text-xs text-ink-500">{login.account.email}</p>
              </div>
              <Button size="sm" variant="secondary" onClick={() => setChosen(login)} aria-label={`Reset password for ${login.name}`}>
                Reset
              </Button>
            </li>
          ))}
        </ul>
      )}
    </Modal>
  )
}
