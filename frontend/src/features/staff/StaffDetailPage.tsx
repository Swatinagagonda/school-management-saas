import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Activity, Archive, BriefcaseBusiness, History, KeyRound, Pencil, Phone } from 'lucide-react'
import { formatMoney } from '@/features/finance/money'
import { showDate, showDateTime } from '@/lib/dates'
import { showPhone } from '@/lib/phone'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import {
  archiveStaff,
  changeStaffStatus,
  fetchStaffMember,
  removeStaffPhoto,
  resetStaffPassword,
  uploadStaffPhoto,
} from '@/api/endpoints/staff'
import { PhotoCard } from '@/components/data/PhotoCard'
import type { StaffStatus, StaffType } from '@/api/types'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { BackLink, PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { useAuth } from '@/features/auth/AuthProvider'
import { TemporaryPasswordDialog } from '@/features/auth/TemporaryPasswordDialog'
import { LastWorkingDayDialog } from './LastWorkingDayDialog'
import { StaffCardPanel } from './StaffCardPanel'
import { StaffLettersCard } from '@/features/hiring/StaffLettersCard'
import { StudentDocumentsCard } from '@/features/students/StudentDocumentsCard'
import { StaffIdCardButton } from '@/features/students/IdCards'

const STATUS_TONES: Record<StaffStatus, BadgeTone> = {
  ACTIVE: 'success',
  ON_LEAVE: 'warning',
  RESIGNED: 'neutral',
  TERMINATED: 'danger',
  SUSPENDED: 'danger',
}

const TYPE_LABELS: Record<StaffType, string> = {
  TEACHING: 'Teaching',
  NON_TEACHING: 'Support',
  ADMIN: 'Administration',
}

const ALL_STATUSES: StaffStatus[] = ['ACTIVE', 'ON_LEAVE', 'RESIGNED', 'TERMINATED', 'SUSPENDED']

function humanise(value: string): string {
  const lower = value.replace(/_/g, ' ').toLowerCase()
  return lower.charAt(0).toUpperCase() + lower.slice(1)
}

/** Statuses that end system access, so the UI can warn before applying them. */
const REVOKES_ACCESS: StaffStatus[] = ['RESIGNED', 'TERMINATED', 'SUSPENDED']

export function StaffDetailPage() {
  const confirm = useConfirm()
  const toast = useToast()
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const [resettingPassword, setResettingPassword] = useState(false)

  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['staff', id],
    queryFn: () => fetchStaffMember(id!),
    enabled: Boolean(id),
  })

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['staff'] })
    void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }

  const statusMutation = useMutation({
    mutationFn: (change: { status: StaffStatus; lastWorkingDay?: string }) => changeStaffStatus(id!, change),
    onSuccess: invalidate,
  })
  // Leaving asks for the last working day (owner, 2026-12-16, V85).
  const [leaving, setLeaving] = useState<StaffStatus | null>(null)
  const [leavingError, setLeavingError] = useState<string | null>(null)

  const archiveMutation = useMutation({
    mutationFn: () => archiveStaff(id!),
    onSuccess: () => {
      invalidate()
      navigate('/staff')
    },
  })

  async function onChangeStatus(status: StaffStatus) {
    if (!data) return
    if (status === 'RESIGNED' || status === 'TERMINATED') {
      setLeavingError(null)
      setLeaving(status)
      return
    }

    // Changing to a departure status also suspends their login, so the
    // confirmation says so rather than surprising the administrator.
    const warning =
      REVOKES_ACCESS.includes(status) && data.hasLogin
        ? ` Their sign-in account will be suspended and all sessions ended.`
        : ''

    const confirmed = await confirm({
      title: `Mark ${data.fullName} as ${humanise(status)}?`,
      description: warning.trim() || undefined,
      confirmLabel: humanise(status),
      tone: REVOKES_ACCESS.includes(status) ? 'danger' : 'default',
    })
    if (!confirmed) return

    try {
      await statusMutation.mutateAsync({ status })
      toast.success(`${data.fullName} is now ${humanise(status).toLowerCase()}.`)
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not change the status.')
    }
  }

  async function onArchive() {
    if (!data) return
    const confirmed = await confirm({
      title: `Archive ${data.fullName}?`,
      description:
        'Their record and history are kept, but they no longer appear in lists' +
        (data.hasLogin ? ' and their sign-in is suspended' : '') +
        '.',
      confirmLabel: 'Archive',
      tone: 'danger',
    })
    if (!confirmed) return

    try {
      await archiveMutation.mutateAsync()
      toast.success(`${data.fullName} archived.`)
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not archive this staff member.')
    }
  }

  if (isPending) {
    return (
      <PageContainer>
        <Card>
          <CardBody className="space-y-4" role="status" aria-label="Loading">
            <span className="sr-only">Loading</span>
            {[0, 1, 2].map((i) => <Skeleton key={i} className="h-10 w-full" />)}
          </CardBody>
        </Card>
      </PageContainer>
    )
  }

  if (isError) {
    return (
      <PageContainer>
        <ErrorState
          title="Could not load this staff member"
          message={error instanceof ApiError ? error.message : 'An unexpected error occurred.'}
          correlationId={error instanceof ApiError ? error.correlationId : undefined}
          onRetry={() => void refetch()}
        />
      </PageContainer>
    )
  }

  return (
    <PageContainer>
      <BackLink to="/staff">Back to staff</BackLink>

      <PageHeader
        title={data.fullName}
        description={`${data.employeeNumber} · ${data.designation} · ${TYPE_LABELS[data.staffType]}`}
        action={
          <div className="flex flex-wrap gap-2">
            {/* Only someone working here gets a card; the server says so too. */}
            {(data.status === 'ACTIVE' || data.status === 'ON_LEAVE') && (
              <StaffIdCardButton staffId={data.id} name={data.fullName} />
            )}
            {can('staff:update') && (
              <Button
                onClick={() => navigate(`/staff/${data.id}/edit`)}
                leftIcon={<Pencil className="size-4" aria-hidden="true" />}
              >
                Edit profile
              </Button>
            )}
            {can('staff:delete') && (
              <Button
                variant="dangerOutline"
                onClick={() => void onArchive()}
                leftIcon={<Archive className="size-4" aria-hidden="true" />}
              >
                Archive
              </Button>
            )}
          </div>
        }
      />

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-2">
          <Card>
            <CardHeader
              title="Employment"
              icon={<BriefcaseBusiness className="size-[18px]" aria-hidden="true" />}
              action={
                <Badge tone={STATUS_TONES[data.status]} withDot>
                  {humanise(data.status)}
                </Badge>
              }
            />
            <CardBody>
              <dl className="grid gap-x-6 gap-y-3 sm:grid-cols-2">
                <Field label="Employee number" value={data.employeeNumber} mono />
                <Field label="Designation" value={data.designation} />
                <Field label="Department" value={data.department} />
                <Field label="Blood group" value={data.bloodGroup} />
                <Field label="Type" value={TYPE_LABELS[data.staffType]} />
                <Field label="Joined" value={showDate(data.joiningDate)} />
                {(data.status === 'RESIGNED' || data.status === 'TERMINATED') && (
                  <Field label="Last working day" value={data.leftOn ? showDate(data.leftOn) : 'Not set yet'} />
                )}
                <Field label="Years of service" value={String(data.yearsOfService)} />
                <Field label="Qualification" value={data.qualification} />
                <Field
                  label="Prior experience"
                  value={data.experienceYears != null ? `${data.experienceYears} years` : undefined}
                />
                {/* Salary lives on this page only, never on the browsable list. */}
                <Field label="Basic salary (monthly)" value={data.basicSalary ? formatMoney(data.basicSalary) : undefined} />
                <Field label="Campus" value={data.campusName} />
              </dl>
            </CardBody>
          </Card>

          <Card>
            <CardHeader title="Contact" icon={<Phone className="size-[18px]" aria-hidden="true" />} />
            <CardBody>
              <dl className="grid gap-x-6 gap-y-3 sm:grid-cols-2">
                <div>
                  <dt className="text-xs text-ink-500">Phone</dt>
                  <dd className="mt-0.5">
                    <a
                      href={`tel:${data.phone}`}
                      className="inline-flex items-center gap-1 text-sm text-brand-600 hover:text-brand-700"
                    >
                      <Phone className="size-3.5" aria-hidden="true" />
                      {showPhone(data.phone)}
                    </a>
                  </dd>
                </div>
                <Field label="Email" value={data.email} />
                <Field label="Date of birth" value={showDate(data.dateOfBirth)} />
                <Field label="Age" value={data.age != null ? String(data.age) : undefined} />
                <Field label="City" value={data.city} />
                {/* Spans both columns, on the field itself: a <dl> may hold only its items. */}
                <Field label="Address" value={data.address} className="sm:col-span-2" />
              </dl>
            </CardBody>
          </Card>
        </div>

        <div className="space-y-6">
          <PhotoCard
            name={data.fullName}
            firstName={data.firstName}
            photoUrl={data.photoUrl}
            canEdit={can('staff:update')}
            inputId="staff-photo-file"
            upload={(file) => uploadStaffPhoto(data.id, file)}
            remove={() => removeStaffPhoto(data.id)}
            invalidate={['staff']}
            hint="It is shown when their ID card is scanned."
          />

          {can('staff:update') && <StaffCardPanel staffId={data.id} firstName={data.firstName} />}

          {/* Hiring letters (owner, 2026-12-16): for those with the Hiring switch. */}
          {can('hiring:manage') && (
            <StaffLettersCard staffId={data.id} name={data.fullName}
              working={data.status === 'ACTIVE' || data.status === 'ON_LEAVE'}
              left={data.status === 'RESIGNED' || data.status === 'TERMINATED'} leftOn={data.leftOn ?? null} />
          )}

          {/* Documents handed in when they joined (owner, 2026-11-07): the admin and principal only. Once the
              person has left, the originals still with the school come first, each with Returned. */}
          {can('staff_document:manage') && (
            <StudentDocumentsCard
              kind="staff"
              studentId={data.id}
              studentName={data.fullName}
              hasLeft={data.status === 'RESIGNED' || data.status === 'TERMINATED'}
            />
          )}

          <Card>
            <CardHeader title="System access" icon={<KeyRound className="size-[18px]" aria-hidden="true" />} />
            <CardBody>
              {data.hasLogin ? (
                <div className="space-y-2">
                  <div className="flex items-center gap-2 text-sm text-ink-900">
                    <KeyRound className="size-4 text-brand-600" aria-hidden="true" />
                    <span className="font-medium">Can sign in</span>
                  </div>
                  <p className="text-sm text-ink-600">{data.loginEmail}</p>
                  <div className="flex flex-wrap gap-1.5 pt-1">
                    {data.roles.map((role) => (
                      <Badge key={role} tone="brand">{humanise(role)}</Badge>
                    ))}
                  </div>
                  {can('user:manage') && (
                    <Button
                      variant="secondary"
                      size="sm"
                      className="mt-2"
                      onClick={() => setResettingPassword(true)}
                      leftIcon={<KeyRound className="size-4" aria-hidden="true" />}
                    >
                      Reset password
                    </Button>
                  )}
                  {resettingPassword && (
                    <TemporaryPasswordDialog
                      name={data.fullName}
                      onClose={() => setResettingPassword(false)}
                      onReset={(temporaryPassword) => resetStaffPassword(data.id, temporaryPassword)}
                    />
                  )}
                </div>
              ) : (
                <p className="text-sm text-ink-500">
                  No sign-in account. Add one by editing this staff member.
                </p>
              )}
            </CardBody>
          </Card>

          {can('staff:update') && (
            <Card>
              <CardHeader
                title="Employment status"
                icon={<Activity className="size-[18px]" aria-hidden="true" />}
                description="A departure also suspends their sign-in."
              />
              <CardBody className="space-y-2">
                {(data.status === 'RESIGNED' || data.status === 'TERMINATED') && (
                  <Button variant="secondary" fullWidth onClick={() => { setLeavingError(null); setLeaving(data.status) }}>
                    {data.leftOn ? 'Change last working day' : 'Add last working day'}
                  </Button>
                )}
                {ALL_STATUSES.filter((s) => s !== data.status).map((status) => (
                  <Button
                    key={status}
                    // Ending someone's employment is not like noting a leave.
                    variant={status === 'TERMINATED' || status === 'SUSPENDED' ? 'dangerOutline' : 'secondary'}
                    fullWidth
                    isLoading={statusMutation.isPending}
                    onClick={() => void onChangeStatus(status)}
                  >
                    Mark as {humanise(status)}
                  </Button>
                ))}
              </CardBody>
            </Card>
          )}

          <Card>
            <CardHeader title="Record" icon={<History className="size-[18px]" aria-hidden="true" />} />
            <CardBody>
              <dl className="space-y-3">
                <Field label="Created" value={showDateTime(data.createdAt)} />
                <Field label="Last updated" value={showDateTime(data.updatedAt)} />
              </dl>
            </CardBody>
          </Card>
        </div>
      </div>
      {leaving && data && (
        <LastWorkingDayDialog name={data.fullName} label={leaving === data.status ? 'Last working day' : `Mark as ${humanise(leaving)}`}
          joiningDate={data.joiningDate} current={leaving === data.status ? data.leftOn : null}
          warning={leaving !== data.status && data.hasLogin ? 'Their sign-in account will be suspended and all sessions ended.' : undefined}
          busy={statusMutation.isPending} error={leavingError}
          onClose={() => setLeaving(null)}
          onConfirm={async (day) => {
            try {
              await statusMutation.mutateAsync({ status: leaving, lastWorkingDay: day })
              toast.success(leaving === data.status ? 'The last working day is saved.' : `${data.fullName} is now ${humanise(leaving).toLowerCase()}.`)
              setLeaving(null)
            } catch (err) {
              setLeavingError(err instanceof ApiError ? err.message : 'Could not save.')
            }
          }} />
      )}
    </PageContainer>
  )
}

function Field({ label, value, mono, className }: { label: string; value?: string; mono?: boolean; className?: string }) {
  return (
    <div className={className}>
      <dt className="text-xs text-ink-500">{label}</dt>
      <dd className={`mt-0.5 text-sm ${mono ? 'font-mono' : ''} text-ink-900`}>
        {value || <span className="text-ink-500">Not recorded</span>}
      </dd>
    </div>
  )
}
