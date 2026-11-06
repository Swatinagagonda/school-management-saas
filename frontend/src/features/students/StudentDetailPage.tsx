import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Activity, Archive, History, Pencil, Phone, Trash2, UserPlus, UserRound, Users } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import {
  archiveStudent,
  changeStudentStatus,
  fetchStudent,
  removeGuardian,
} from '@/api/endpoints/students'
import type { StudentStatus } from '@/api/types'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { BackLink, PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { PrintLink } from '@/features/finance/print/PrintLink'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { PORTAL_MANAGE_PERMISSION } from '@/features/auth/access'
import { useAuth } from '@/features/auth/AuthProvider'
import { JustAdmittedNote } from './AdmissionReceipt'
import { GuardianAlertChoices } from './GuardianAlertChoices'
import { StudentIdCardButton } from './IdCards'
import { PortalAccessPanel } from './PortalAccessPanel'
import { StudentPhotoCard } from './StudentPhotoCard'
import { LeaveSchoolDialog } from './LeaveSchoolDialog'
import { StudentHistory } from './StudentHistory'
import { StudentDocumentsCard } from './StudentDocumentsCard'
import { LEFT_STATUSES, STUDENT_STATUS_LABEL } from './statusLabels'
import { showDate, showDateTime } from '@/lib/dates'
import { showPhone } from '@/lib/phone'

const STATUS_TONES: Record<StudentStatus, BadgeTone> = {
  ACTIVE: 'success',
  INACTIVE: 'neutral',
  GRADUATED: 'info',
  TRANSFERRED: 'warning',
  WITHDRAWN: 'danger',
}

export function StudentDetailPage() {
  const confirm = useConfirm()
  const toast = useToast()
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()
  const { can } = useAuth()
  // Set by the admission form when it opens this page for the child it just admitted.
  // Shown once: the browser would otherwise bring the note back on every refresh.
  const [justAdmitted] = useState(() => (location.state as { admitted?: boolean } | null)?.admitted === true)
  useEffect(() => {
    if (justAdmitted) navigate(location.pathname, { replace: true, state: null })
  }, [justAdmitted, navigate, location.pathname])

  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['students', id],
    queryFn: () => fetchStudent(id!),
    enabled: Boolean(id),
  })

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['students'] })
    void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }

  // Marking as left asks for the day and reason, and warns about unpaid fees (owner, 2026-11-06).
  const [leaving, setLeaving] = useState<StudentStatus | null>(null)

  const statusMutation = useMutation({
    mutationFn: (status: StudentStatus) => changeStudentStatus(id!, { status }),
    onSuccess: invalidate,
  })

  const archiveMutation = useMutation({
    mutationFn: () => archiveStudent(id!),
    onSuccess: () => {
      invalidate()
      navigate('/students')
    },
  })

  const removeGuardianMutation = useMutation({
    mutationFn: (guardianId: string) => removeGuardian(id!, guardianId),
    onSuccess: invalidate,
  })

  async function onArchive() {
    if (!data) return
    const confirmed = await confirm({
      title: `Archive ${data.fullName}?`,
      description:
        'Their record and history are kept, but they no longer appear in lists.',
      confirmLabel: 'Archive',
      tone: 'danger',
    })
    if (!confirmed) return

    try {
      await archiveMutation.mutateAsync()
      toast.success(`${data.fullName} archived.`)
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not archive this student.')
    }
  }

  async function onRemoveGuardian(guardianId: string, name: string) {
    const confirmed = await confirm({
      title: `Unlink ${name}?`,
      description: 'The guardian record itself is kept and stays linked to any siblings.',
      confirmLabel: 'Unlink guardian',
      tone: 'danger',
    })
    if (!confirmed) return

    try {
      await removeGuardianMutation.mutateAsync(guardianId)
      toast.success(`${name} unlinked.`)
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not unlink this guardian.')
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
          title="Could not load this student"
          message={error instanceof ApiError ? error.message : 'An unexpected error occurred.'}
          correlationId={error instanceof ApiError ? error.correlationId : undefined}
          onRetry={() => void refetch()}
        />
      </PageContainer>
    )
  }

  return (
    <PageContainer>
      <BackLink to="/students">Back to students</BackLink>

      <PageHeader
        title={data.fullName}
        description={`${data.admissionNumber} · ${data.age} years old${
          data.campusName ? ` · ${data.campusName}` : ''
        }`}
        action={
          <div className="flex flex-wrap gap-2">
            {/* One button for the admission papers (owner, 2026-11-06): the form opens to print, with the
                receipt PDF beside Print there. */}
            <PrintLink to={`/print/admission-form/${data.id}`} label="Admission form" />
            {/* Only a child studying here now gets a card; the server says the same. */}
            {data.status === 'ACTIVE' && <StudentIdCardButton studentId={data.id} name={data.fullName} />}
            {can('student:update') && (
              <Button
                                onClick={() => navigate(`/students/${data.id}/edit`)}
                leftIcon={<Pencil className="size-4" aria-hidden="true" />}
              >
                Edit
              </Button>
            )}
            {can('student:delete') && (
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

      {justAdmitted && <JustAdmittedNote studentId={data.id} name={data.fullName} />}

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-2">
          <Card>
            <CardHeader
              title="Profile"
              icon={<UserRound className="size-[18px]" aria-hidden="true" />}
              action={<Badge tone={STATUS_TONES[data.status]} withDot>
                {STUDENT_STATUS_LABEL[data.status]}
              </Badge>}
            />
            <CardBody>
              <dl className="grid gap-x-6 gap-y-3 sm:grid-cols-2">
                <Field label="Admission number" value={data.admissionNumber} mono />
                <Field label="Date of birth" value={showDate(data.dateOfBirth)} />
                <Field
                  label="Gender"
                  value={data.gender.charAt(0) + data.gender.slice(1).toLowerCase()}
                />
                <Field label="Admission date" value={showDate(data.admissionDate)} />
                {data.leftOn && (
                  <Field
                    label="Left the school"
                    value={`${showDate(data.leftOn)} · ${STUDENT_STATUS_LABEL[data.status]}${data.leavingReason ? ` · ${data.leavingReason}` : ''}`}
                  />
                )}
                <Field label="Blood group" value={data.bloodGroup} />
                <Field label="Nationality" value={data.nationality} />
                <Field label="Religion" value={data.religion} />
                <Field label="Previous school" value={data.previousSchool} />
                <Field label="Phone" value={showPhone(data.phone)} />
                <Field label="Email" value={data.email} />
                <Field label="City" value={data.city} />
                {/* Spans both columns, on the field itself: a <dl> may hold only its items. */}
                <Field label="Address" value={data.address} className="sm:col-span-2" />
              </dl>
            </CardBody>
          </Card>

          <Card>
            <CardHeader
              title="Guardians"
              icon={<Users className="size-[18px]" aria-hidden="true" />}
              description={`${data.guardians.length} linked`}
              action={
                can('student:update') ? (
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => navigate(`/students/${data.id}/guardians/new`)}
                    leftIcon={<UserPlus className="size-4" aria-hidden="true" />}
                  >
                    Add
                  </Button>
                ) : null
              }
            />
            <CardBody className="p-0">
              {data.guardians.length === 0 ? (
                <EmptyState
                  title="No guardians recorded"
                  description="Add a guardian so the school can contact someone about this student."
                  action={
                    can('student:update') ? (
                      <Button
                        variant="secondary"
                        onClick={() => navigate(`/students/${data.id}/guardians/new`)}
                      >
                        Add guardian
                      </Button>
                    ) : undefined
                  }
                />
              ) : (
                <ul className="divide-y divide-ink-200">
                  {data.guardians.map((guardian) => (
                    <li key={guardian.id} className="flex flex-wrap items-center gap-3 px-5 py-4">
                      <div className="min-w-0 flex-1">
                        <div className="flex items-center gap-2">
                          <p className="font-medium text-ink-900">{guardian.fullName}</p>
                          {guardian.primary && <Badge tone="brand">Primary</Badge>}
                        </div>
                        <p className="mt-0.5 text-xs text-ink-500">
                          {guardian.relationship.charAt(0) +
                            guardian.relationship.slice(1).toLowerCase()}
                          {guardian.occupation ? ` · ${guardian.occupation}` : ''}
                        </p>
                        <a
                          href={`tel:${guardian.phone}`}
                          className="mt-1 inline-flex items-center gap-1 text-xs text-brand-600 hover:text-brand-700"
                        >
                          <Phone className="size-3" aria-hidden="true" />
                          {showPhone(guardian.phone)}
                        </a>
                        {/* Only what is on file: a missing detail is simply not shown. */}
                        {(guardian.alternatePhone || guardian.email || guardian.address) && (
                          <dl className="mt-1.5 space-y-0.5 text-xs text-ink-500">
                            {guardian.alternatePhone && (
                              <div><dt className="inline">Alternate phone: </dt><dd className="inline text-ink-700">{guardian.alternatePhone}</dd></div>
                            )}
                            {guardian.email && (
                              <div><dt className="inline">Email: </dt><dd className="inline break-all text-ink-700">{guardian.email}</dd></div>
                            )}
                            {guardian.address && (
                              <div><dt className="inline">Address: </dt><dd className="inline text-ink-700">{guardian.address}</dd></div>
                            )}
                          </dl>
                        )}
                        <GuardianAlertChoices studentId={data.id} guardian={guardian} canEdit={can('student:update')} />
                      </div>

                      {can('student:update') && (
                        <Button
                          variant="dangerGhost"
                          size="sm"
                          onClick={() => void onRemoveGuardian(guardian.id, guardian.fullName)}
                          leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                        >
                          Unlink
                        </Button>
                      )}
                    </li>
                  ))}
                </ul>
              )}
            </CardBody>
          </Card>

          <StudentDocumentsCard studentId={data.id} hasLeft={LEFT_STATUSES.includes(data.status)} studentName={data.fullName} />

          <StudentHistory studentId={data.id} />

          {can(PORTAL_MANAGE_PERMISSION) && <PortalAccessPanel studentId={data.id} />}
        </div>

        <div className="space-y-6">
          <StudentPhotoCard student={data} canEdit={can('student:update')} />

          {can('student:update') && (
            <Card>
              <CardHeader title="Status" icon={<Activity className="size-[18px]" aria-hidden="true" />} description="Changing this is recorded in the log." />
              <CardBody className="space-y-2">
                {(['ACTIVE', 'INACTIVE', 'GRADUATED', 'TRANSFERRED', 'WITHDRAWN'] as StudentStatus[])
                  .filter((s) => s !== data.status)
                  .map((status) => (
                    <Button
                      key={status}
                      variant={status === 'WITHDRAWN' ? 'dangerOutline' : 'secondary'}
                      fullWidth
                      isLoading={statusMutation.isPending}
                      onClick={() => (LEFT_STATUSES.includes(status) ? setLeaving(status) : statusMutation.mutate(status))}
                    >
                      Mark as {STUDENT_STATUS_LABEL[status]}
                    </Button>
                  ))}
                {leaving && (
                  <LeaveSchoolDialog
                    key={leaving}
                    student={data}
                    initialStatus={leaving}
                    open
                    onClose={() => setLeaving(null)}
                    onDone={() => toast.success(`${data.fullName} marked as ${STUDENT_STATUS_LABEL[leaving].toLowerCase()}.`)}
                  />
                )}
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
