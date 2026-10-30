import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, KeyRound, ShieldCheck, ShieldOff, UserPlus, Wand2 } from 'lucide-react'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import {
  createGuardianAccount,
  createStudentAccount,
  fetchPortalAccounts,
  reinstatePortalAccount,
  resetPortalPassword,
  revokePortalAccount,
  setPortalAccess,
  type PortalOwner,
} from '@/api/endpoints/portalAccounts'
import type { PortalAccountsResponse, PortalAccountView } from '@/api/types'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Input } from '@/components/ui/Input'
import { Modal } from '@/components/ui/Modal'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { TemporaryPasswordDialog } from '@/features/auth/TemporaryPasswordDialog'
import { cn } from '@/lib/cn'
import { generateTemporaryPassword } from '@/lib/password'
import { showDateTime } from '@/lib/dates'

/** Who a login is being created for, and in which shapes. */
type CreateTarget =
  | { kind: 'student'; id: string; name: string }
  | { kind: 'guardian'; id: string; name: string }

function errorMessage(error: unknown, fallback: string) {
  return error instanceof ApiError ? error.message : fallback
}

function humanize(value: string) {
  return value.charAt(0) + value.slice(1).toLowerCase().replaceAll('_', ' ')
}

/**
 * Who can see this student in the parent and student portal.
 *
 * Two independent switches, both shown here because an administrator needs
 * both to answer "can this parent see this child?":
 *
 * - **the login** -- whether the guardian (or the student) has a portal
 *   account at all, and whether it is active or revoked;
 * - **access to this child** -- per guardian and per child, so a parent with a
 *   login may see one sibling and not another.
 *
 * Every rule lives on the server (portal:manage, current students only, one
 * login per guardian, a shared staff login keeping its staff access). The
 * panel only offers what the server will accept and shows its refusals.
 */
export function PortalAccessPanel({ studentId }: { studentId: string }) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const [creating, setCreating] = useState<CreateTarget | null>(null)
  const [resetting, setResetting] = useState<{ owner: PortalOwner; name: string } | null>(null)

  const queryKey = ['portal-accounts', studentId]
  const query = useQuery({ queryKey, queryFn: () => fetchPortalAccounts(studentId) })
  const refresh = () => void queryClient.invalidateQueries({ queryKey })

  const toggle = useMutation({
    mutationFn: ({ guardianId, on }: { guardianId: string; on: boolean }) =>
      setPortalAccess(studentId, guardianId, on),
    onSuccess: (data) => queryClient.setQueryData(queryKey, data),
  })

  const revoke = useMutation({
    mutationFn: (owner: PortalOwner) => revokePortalAccount(owner),
    onSuccess: refresh,
  })
  const reinstate = useMutation({
    mutationFn: (owner: PortalOwner) => reinstatePortalAccount(owner),
    onSuccess: refresh,
  })

  async function onToggle(guardianId: string, name: string, on: boolean) {
    try {
      await toggle.mutateAsync({ guardianId, on })
      toast.success(on ? `${name} can now see this student.` : `${name} can no longer see this student.`)
    } catch (err) {
      toast.error(errorMessage(err, 'Could not change portal access.'))
    }
  }

  async function onRevoke(owner: PortalOwner, name: string, account: PortalAccountView) {
    const confirmed = await confirm({
      title: `Revoke ${name}'s portal login?`,
      description: account.alsoStaff
        ? 'They are signed out of the portal at once. This login is also a staff login; their staff access is kept.'
        : 'They are signed out at once and cannot sign in again until the login is reinstated.',
      confirmLabel: 'Revoke login',
      tone: 'danger',
    })
    if (!confirmed) return
    try {
      await revoke.mutateAsync(owner)
      toast.success(`${name}'s portal login revoked.`)
    } catch (err) {
      toast.error(errorMessage(err, 'Could not revoke this login.'))
    }
  }

  async function onReinstate(owner: PortalOwner, name: string) {
    try {
      await reinstate.mutateAsync(owner)
      toast.success(`${name}'s portal login reinstated.`)
    } catch (err) {
      toast.error(errorMessage(err, 'Could not reinstate this login.'))
    }
  }

  const busy = revoke.isPending || reinstate.isPending

  return (
    <Card>
      <CardHeader
        title="Portal access"
        icon={<ShieldCheck className="size-[18px]" aria-hidden="true" />}
        description="Parent and student logins, and which guardians can see this student."
      />
      {query.isPending ? (
        <CardBody className="space-y-3" role="status" aria-label="Loading portal access">
          <span className="sr-only">Loading portal access</span>
          {[0, 1, 2].map((i) => <Skeleton key={i} className="h-10 w-full" />)}
        </CardBody>
      ) : query.isError ? (
        <CardBody>
          <ErrorState
            title="Could not load portal access"
            message={errorMessage(query.error, 'An unexpected error occurred.')}
            correlationId={query.error instanceof ApiError ? query.error.correlationId : undefined}
            onRetry={() => void query.refetch()}
          />
        </CardBody>
      ) : (
        <PanelBody
          data={query.data}
          busy={busy}
          toggling={toggle.isPending ? (toggle.variables?.guardianId ?? null) : null}
          onCreate={setCreating}
          onToggle={(guardianId, name, on) => void onToggle(guardianId, name, on)}
          onRevoke={(owner, name, account) => void onRevoke(owner, name, account)}
          onReinstate={(owner, name) => void onReinstate(owner, name)}
          onResetPassword={(owner, name) => setResetting({ owner, name })}
        />
      )}

      {resetting && (
        <TemporaryPasswordDialog
          name={resetting.name}
          onClose={() => setResetting(null)}
          onReset={async (temporaryPassword) => {
            await resetPortalPassword(resetting.owner, temporaryPassword)
            refresh()
          }}
        />
      )}

      {creating && (
        <CreateLoginModal
          target={creating}
          onClose={() => setCreating(null)}
          onCreated={(account) => {
            refresh()
            setCreating(null)
            toast.success(
              account.alsoStaff
                ? `${creating.name} can now use their staff login for the portal.`
                : `Portal login created for ${creating.name}. Share the temporary password with them securely.`,
            )
          }}
        />
      )}
    </Card>
  )
}

interface PanelBodyProps {
  data: PortalAccountsResponse
  busy: boolean
  toggling: string | null
  onCreate: (target: CreateTarget) => void
  onToggle: (guardianId: string, name: string, on: boolean) => void
  onRevoke: (owner: PortalOwner, name: string, account: PortalAccountView) => void
  onReinstate: (owner: PortalOwner, name: string) => void
  onResetPassword: (owner: PortalOwner, name: string) => void
}

function PanelBody({
  data,
  busy,
  toggling,
  onCreate,
  onToggle,
  onRevoke,
  onReinstate,
  onResetPassword,
}: PanelBodyProps) {
  const current = data.studentStatus === 'ACTIVE'
  const studentOwner: PortalOwner = { kind: 'student', id: data.studentId }

  return (
    <CardBody className="p-0">
      <ul className="divide-y divide-ink-200">
        <li className="space-y-3 px-5 py-4">
          <div className="flex flex-wrap items-start gap-3">
            <div className="min-w-0 flex-1">
              <p className="font-medium text-ink-900">{data.studentName}</p>
              <p className="mt-0.5 text-xs text-ink-500">Student login</p>
            </div>
            <AccountBadge account={data.account} />
          </div>
          <AccountDetails account={data.account} />
          {!current && (
            <p className="text-xs text-ink-500">
              Only a current student can use the portal. This student is {humanize(data.studentStatus).toLowerCase()}.
            </p>
          )}
          <AccountActions
            name={data.studentName}
            account={data.account}
            busy={busy}
            canCreate={current}
            canReinstate={current}
            onCreate={() => onCreate({ kind: 'student', id: data.studentId, name: data.studentName })}
            onRevoke={(account) => onRevoke(studentOwner, data.studentName, account)}
            onReinstate={() => onReinstate(studentOwner, data.studentName)}
            onResetPassword={() => onResetPassword(studentOwner, data.studentName)}
          />
        </li>

        {data.guardians.length === 0 && (
          <li className="px-5 py-4 text-sm text-ink-500">
            No guardians are linked. Add one above to give a parent portal access.
          </li>
        )}

        {data.guardians.map((guardian) => {
          const owner: PortalOwner = { kind: 'guardian', id: guardian.guardianId }
          return (
            <li key={guardian.guardianId} className="space-y-3 px-5 py-4">
              <div className="flex flex-wrap items-start gap-3">
                <div className="min-w-0 flex-1">
                  <p className="font-medium text-ink-900">{guardian.fullName}</p>
                  <p className="mt-0.5 text-xs text-ink-500">{humanize(guardian.relationship)} · Parent login</p>
                </div>
                <AccountBadge account={guardian.account} />
              </div>
              <AccountDetails account={guardian.account} />

              <AccessSwitch
                label={`${guardian.fullName} can see ${data.studentName}`}
                checked={guardian.portalAccess}
                pending={toggling === guardian.guardianId}
                onChange={(on) => onToggle(guardian.guardianId, guardian.fullName, on)}
                hint={
                  guardian.portalAccess && !guardian.account
                    ? 'Takes effect once they have a portal login.'
                    : undefined
                }
              />

              <AccountActions
                name={guardian.fullName}
                account={guardian.account}
                busy={busy}
                canCreate
                canReinstate
                onCreate={() => onCreate({ kind: 'guardian', id: guardian.guardianId, name: guardian.fullName })}
                onRevoke={(account) => onRevoke(owner, guardian.fullName, account)}
                onReinstate={() => onReinstate(owner, guardian.fullName)}
                onResetPassword={() => onResetPassword(owner, guardian.fullName)}
              />
            </li>
          )
        })}
      </ul>
    </CardBody>
  )
}

/* -------------------------------------------------------------- pieces */

function accountState(account: PortalAccountView | null): { label: string; tone: BadgeTone } {
  if (!account) return { label: 'No login', tone: 'neutral' }
  if (!account.enabled) return { label: 'Revoked', tone: 'danger' }
  if (account.mustChangePassword) return { label: 'Awaiting first sign-in', tone: 'warning' }
  return { label: 'Active', tone: 'success' }
}

function AccountBadge({ account }: { account: PortalAccountView | null }) {
  const { label, tone } = accountState(account)
  return (
    <Badge tone={tone} withDot>
      {label}
    </Badge>
  )
}

function AccountDetails({ account }: { account: PortalAccountView | null }) {
  if (!account) return null
  return (
    <dl className="grid gap-x-6 gap-y-2 text-sm sm:grid-cols-2">
      <div className="min-w-0">
        <dt className="text-xs text-ink-500">{account.email ? 'Sign-in email' : 'Signs in with'}</dt>
        <dd className="mt-0.5 break-all text-ink-900">
          {account.email ?? `A code sent to ${account.phoneOnly ?? 'their mobile'}`}
        </dd>
      </div>
      <div>
        <dt className="text-xs text-ink-500">Last signed in</dt>
        <dd className="mt-0.5 text-ink-900">
          {account.lastLoginAt ? showDateTime(account.lastLoginAt) : 'Never'}
        </dd>
      </div>
      {account.alsoStaff && (
        <p className="text-xs text-ink-500 sm:col-span-2">
          This is also their staff login. Revoking it removes portal access only.
        </p>
      )}
    </dl>
  )
}

interface AccountActionsProps {
  name: string
  account: PortalAccountView | null
  busy: boolean
  canCreate: boolean
  canReinstate: boolean
  onCreate: () => void
  onRevoke: (account: PortalAccountView) => void
  onReinstate: () => void
  onResetPassword: () => void
}

function AccountActions({
  name,
  account,
  busy,
  canCreate,
  canReinstate,
  onCreate,
  onRevoke,
  onReinstate,
  onResetPassword,
}: AccountActionsProps) {
  if (!account) {
    return canCreate ? (
      <Button
        variant="secondary"
        size="sm"
        onClick={onCreate}
        aria-label={`Create portal login for ${name}`}
        leftIcon={<UserPlus className="size-4" aria-hidden="true" />}
      >
        Create login
      </Button>
    ) : null
  }

  if (account.enabled) {
    return (
      <div className="-ml-3 flex flex-wrap gap-1">
        {/* A phone-only login has no password: its owner asks for a new code. */}
        {account.email && (
          <Button
            variant="ghost"
            size="sm"
            disabled={busy}
            onClick={onResetPassword}
            aria-label={`Reset password for ${name}`}
            leftIcon={<KeyRound className="size-4" aria-hidden="true" />}
          >
            Reset password
          </Button>
        )}
        <Button
          variant="ghost"
          size="sm"
          disabled={busy}
          onClick={() => onRevoke(account)}
          aria-label={`Revoke portal login for ${name}`}
          leftIcon={<ShieldOff className="size-4" aria-hidden="true" />}
        >
          Revoke login
        </Button>
      </div>
    )
  }

  return canReinstate ? (
    <Button
      variant="secondary"
      size="sm"
      disabled={busy}
      onClick={onReinstate}
      aria-label={`Reinstate portal login for ${name}`}
      leftIcon={<ShieldCheck className="size-4" aria-hidden="true" />}
    >
      Reinstate login
    </Button>
  ) : null
}

interface AccessSwitchProps {
  label: string
  checked: boolean
  pending: boolean
  hint?: string
  onChange: (checked: boolean) => void
}

function AccessSwitch({ label, checked, pending, hint, onChange }: AccessSwitchProps) {
  return (
    <div>
      <div className="flex items-center gap-3">
        <button
          type="button"
          role="switch"
          aria-checked={checked}
          aria-label={label}
          disabled={pending}
          onClick={() => onChange(!checked)}
          className={cn(
            'relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors',
            'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand-600',
            'disabled:opacity-60',
            checked ? 'bg-brand-600' : 'bg-ink-300',
          )}
        >
          <span
            aria-hidden="true"
            className={cn(
              'inline-block size-5 rounded-full bg-white shadow transition-transform',
              checked ? 'translate-x-5.5' : 'translate-x-0.5',
            )}
          />
        </button>
        <span className="text-sm text-ink-700">
          {checked ? 'Can see this student in the portal' : 'Cannot see this student in the portal'}
        </span>
      </div>
      {hint && <p className="mt-1 text-xs text-ink-500">{hint}</p>}
    </div>
  )
}

/* ------------------------------------------------------- create a login */

const createSchema = z
  .object({
    mode: z.enum(['phone', 'new', 'existing']),
    email: z.string().trim().max(255),
    initialPassword: z.string(),
  })
  .superRefine((values, ctx) => {
    if (values.mode === 'phone') return
    if (!values.email) {
      ctx.addIssue({ code: 'custom', path: ['email'], message: 'Email is required' })
    } else if (!z.string().email().safeParse(values.email).success) {
      ctx.addIssue({ code: 'custom', path: ['email'], message: 'Enter a valid email address' })
    }
    if (values.mode !== 'new') return
    if (values.initialPassword.length < 10) {
      ctx.addIssue({ code: 'custom', path: ['initialPassword'], message: 'Use at least 10 characters' })
    } else if (values.initialPassword.length > 200) {
      ctx.addIssue({ code: 'custom', path: ['initialPassword'], message: 'Use at most 200 characters' })
    }
  })

type CreateValues = z.infer<typeof createSchema>

function CreateLoginModal({
  target,
  onClose,
  onCreated,
}: {
  target: CreateTarget
  onClose: () => void
  onCreated: (account: PortalAccountView) => void
}) {
  const [formError, setFormError] = useState<string | null>(null)
  const {
    register,
    handleSubmit,
    control,
    setValue,
    formState: { errors, isSubmitting },
  } = useForm<CreateValues>({
    resolver: zodResolver(createSchema),
    // By phone first: no email to type and no password to remember.
    defaultValues: { mode: 'phone', email: '', initialPassword: '' },
  })
  const mode = useWatch({ control, name: 'mode' })

  async function onSubmit(values: CreateValues) {
    setFormError(null)
    try {
      const account =
        target.kind === 'student'
          ? await createStudentAccount(target.id, values.mode === 'phone'
              ? { phoneOnly: true }
              : { email: values.email, initialPassword: values.initialPassword })
          : await createGuardianAccount(
              target.id,
              values.mode === 'phone'
                ? { phoneOnly: true }
                : values.mode === 'existing'
                  ? { email: values.email, linkExistingAccount: true }
                  : { email: values.email, initialPassword: values.initialPassword },
            )
      onCreated(account)
    } catch (err) {
      setFormError(errorMessage(err, 'Could not create this login.'))
    }
  }

  const formId = `portal-login-${target.id}`

  return (
    <Modal
      open
      onClose={onClose}
      title={`Portal login for ${target.name}`}
      description={
        target.kind === 'guardian'
          ? 'Creating a login does not show them any child. Switch on access per child afterwards.'
          : 'The student sees only their own records.'
      }
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" form={formId} isLoading={isSubmitting}>
            Create login
          </Button>
        </>
      }
    >
      <form id={formId} onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
        {formError && (
          <div
            role="alert"
            className="flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
          >
            <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <span>{formError}</span>
          </div>
        )}

        <fieldset className="space-y-2">
          <legend className="mb-1.5 text-sm font-medium text-ink-700">How they sign in</legend>
          <label className="flex items-start gap-2 text-sm text-ink-700">
            <input type="radio" value="phone" {...register('mode')} className="mt-0.5 size-4" />
            <span>
              With a code sent to their mobile
              <span className="block text-xs text-ink-500">
                No email or password. The code goes to the mobile number the school has for{' '}
                {target.kind === 'student' ? 'the student' : 'them'}.
              </span>
            </span>
          </label>
          <label className="flex items-start gap-2 text-sm text-ink-700">
            <input type="radio" value="new" {...register('mode')} className="mt-0.5 size-4" />
            <span>With an email and a password</span>
          </label>
          {target.kind === 'guardian' && (
            <label className="flex items-start gap-2 text-sm text-ink-700">
              <input type="radio" value="existing" {...register('mode')} className="mt-0.5 size-4" />
              <span>
                Their existing staff login
                <span className="block text-xs text-ink-500">
                  For a member of staff whose child is at the school. Their password is unchanged.
                </span>
              </span>
            </label>
          )}
        </fieldset>

        {mode !== 'phone' && (
          <Input
            label={mode === 'existing' ? 'Staff login email' : 'Sign-in email'}
            type="email"
            autoComplete="off"
            required
            error={errors.email?.message}
            {...register('email')}
          />
        )}

        {mode === 'new' && (
          <div className="space-y-2">
            <Input
              label="Temporary password"
              type="text"
              autoComplete="off"
              required
              leftIcon={<KeyRound className="size-4" aria-hidden="true" />}
              hint="They must replace it the first time they sign in."
              error={errors.initialPassword?.message}
              {...register('initialPassword')}
            />
            <Button
              variant="ghost"
              size="sm"
              onClick={() =>
                setValue('initialPassword', generateTemporaryPassword(), { shouldValidate: true })
              }
              leftIcon={<Wand2 className="size-4" aria-hidden="true" />}
            >
              Generate a password
            </Button>
          </div>
        )}
      </form>
    </Modal>
  )
}
