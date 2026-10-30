import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { KeyRound } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { changeStaffLoginRole, fetchGrantableRoles } from '@/api/endpoints/staff'
import type { GrantableRole, StaffDetail } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'

/**
 * A school admin changes what a staff member's sign-in may do.
 *
 * <p>Shown only to a school admin (user:manage), and only for a staff member
 * with a sign-in. Never for yourself: the server refuses that too, and so
 * does "the last school admin who can sign in" -- its message is shown here.
 */
export function LoginRoleCard({ staff }: { staff: StaffDetail }) {
  const { can, user } = useAuth()
  const isSelf = Boolean(user?.email && staff.loginEmail && user.email.toLowerCase() === staff.loginEmail.toLowerCase())
  const current = staff.roles.find((r) => r !== 'PARENT' && r !== 'STUDENT') as GrantableRole | undefined

  if (!can('user:manage') || !staff.loginEmail) return null

  return (
    <Card>
      <CardHeader
        title="Sign-in role"
        description="What this person can see and do after signing in."
        icon={<KeyRound className="size-[18px]" aria-hidden="true" />}
      />
      <CardBody>
        {isSelf
          ? <p className="text-sm text-ink-600">You cannot change your own role. Another school admin can.</p>
          : <RolePicker staff={staff} current={current} />}
      </CardBody>
    </Card>
  )
}

function RolePicker({ staff, current }: { staff: StaffDetail; current: GrantableRole | undefined }) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const confirm = useConfirm()
  const [chosen, setChosen] = useState<GrantableRole | ''>(current ?? '')
  const [error, setError] = useState<string | null>(null)

  const options = useQuery({ queryKey: ['staff', 'grantable-roles'], queryFn: fetchGrantableRoles })
  const name = (code: string | undefined) => options.data?.find((o) => o.code === code)?.name ?? code ?? 'none'
  const description = options.data?.find((o) => o.code === chosen)?.description

  const change = useMutation({
    mutationFn: (roleCode: GrantableRole) => changeStaffLoginRole(staff.id, roleCode),
    onSuccess: (updated) => {
      queryClient.setQueryData(['staff', staff.id], updated)
      void queryClient.invalidateQueries({ queryKey: ['staff'] })
      toast.success(`${staff.fullName} is now ${name(chosen || undefined)}. They have been signed out.`)
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not change the role.'),
  })

  async function submit() {
    if (!chosen || chosen === current) return
    setError(null)
    const ok = await confirm({
      title: `Change ${staff.fullName}'s role?`,
      description: `From ${name(current)} to ${name(chosen)}. They will be signed out everywhere, `
        + 'and see what the new role allows when they sign in again. The change is recorded in the audit log.',
      confirmLabel: 'Change role',
    })
    if (ok) change.mutate(chosen)
  }

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-end gap-3">
        <div className="min-w-0 flex-1">
          <label htmlFor="login-role" className="mb-1.5 block text-sm font-medium text-ink-700">Role</label>
          <select
            id="login-role"
            className={fieldStyles}
            value={chosen}
            disabled={options.isPending}
            onChange={(e) => { setChosen(e.target.value as GrantableRole); setError(null) }}
          >
            {options.isPending && <option value="">Loading roles…</option>}
            {options.data?.map((o) => (
              <option key={o.code} value={o.code}>{o.name}{o.code === current ? ' (current)' : ''}</option>
            ))}
          </select>
        </div>
        <Button type="button" onClick={() => void submit()} isLoading={change.isPending}
          disabled={!chosen || chosen === current}>
          Change role
        </Button>
      </div>
      {description && <p className="text-xs text-ink-500">{description}</p>}
      {options.isError && <p role="alert" className="text-sm text-danger-700">The roles could not be loaded.</p>}
      {error && <p role="alert" className="text-sm text-danger-700">{error}</p>}
    </div>
  )
}
