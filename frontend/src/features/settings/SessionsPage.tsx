import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, CalendarRange, Pencil, Plus } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import { createSession, fetchSessions, setCurrentSession, updateSession } from '@/api/endpoints/schoolAdmin'
import type { AcademicSession } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { localToday, showDate } from '@/lib/dates'
import { useSaved } from '@/lib/useSaved'

const schema = z
  .object({
    name: z.string().min(1, 'Session name is required').max(40),
    startDate: z.string().min(1, 'Start date is required'),
    endDate: z.string().min(1, 'End date is required'),
  })
  // Cross-field rule, checked here for instant feedback. The server enforces
  // it independently, and also rejects overlaps with other sessions -- which
  // only the server can know.
  .refine((v) => new Date(v.endDate) > new Date(v.startDate), {
    message: 'The end date must be after the start date',
    path: ['endDate'],
  })

type FormValues = z.infer<typeof schema>

export function SessionsPage() {
  const confirm = useConfirm()
  const button = useSaved()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [showForm, setShowForm] = useState(false)
  // The session being edited; null while adding a new one.
  const [editing, setEditing] = useState<AcademicSession | null>(null)
  const [formError, setFormError] = useState<string | null>(null)

  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['settings', 'sessions'],
    queryFn: fetchSessions,
  })

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({ resolver: zodResolver(schema) })

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['settings', 'sessions'] })
    void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }

  const createMutation = useMutation({ mutationFn: createSession, onSuccess: invalidate })
  const updateMutation = useMutation({
    mutationFn: ({ id, values }: { id: string; values: FormValues }) => updateSession(id, values),
    onSuccess: invalidate,
  })
  const setCurrentMutation = useMutation({ mutationFn: setCurrentSession, onSuccess: invalidate })

  function openCreate() {
    button.finishNow()
    setFormError(null)
    setEditing(null)
    reset({ name: '', startDate: '', endDate: '' })
    setShowForm(true)
  }

  function openEdit(session: AcademicSession) {
    button.finishNow()
    setFormError(null)
    setEditing(session)
    reset({ name: session.name, startDate: session.startDate, endDate: session.endDate })
    setShowForm(true)
    // The form is above the list: bring it into view.
    requestAnimationFrame(() => document.getElementById('session-form')?.scrollIntoView?.({ block: 'nearest', behavior: 'smooth' }))
  }

  function closeForm() {
    setShowForm(false)
    setEditing(null)
  }

  async function onSubmit(values: FormValues) {
    setFormError(null)
    try {
      if (editing) {
        await updateMutation.mutateAsync({ id: editing.id, values })
        toast.success(`${values.name} is saved.`)
      } else {
        await createMutation.mutateAsync(values)
      }
      button.markSavedThen(closeForm)
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : editing ? 'Could not save this session.' : 'Could not create this session.')
    }
  }

  async function onSetCurrent(session: AcademicSession) {
    // A year that has not started yet is rarely meant (owner, 2026-11-06): say so before switching.
    const notStarted = session.startDate > localToday()
    const confirmed = await confirm({
      title: `Make ${session.name} the current session?`,
      description:
        (notStarted ? `${session.name} starts on ${showDate(session.startDate)}, which is after today. ` : '') +
        'New attendance, fee bills and exams will be recorded against it. ' +
        'Existing records keep the session they were created in.',
      confirmLabel: notStarted ? 'Switch anyway' : 'Switch session',
    })
    if (!confirmed) return

    try {
      await setCurrentMutation.mutateAsync(session.id)
      toast.success(`${session.name} is now the current session.`)
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not change the current session.')
    }
  }

  return (
    <PageContainer>
      <PageHeader
        title="Academic sessions"
        description="Attendance, fees and exams are all recorded against a session."
        action={
          <Button onClick={openCreate} leftIcon={<Plus className="size-4" aria-hidden="true" />}>
            Add session
          </Button>
        }
      />

      {showForm && (
        <Card className="mb-6" id="session-form">
          <CardHeader
            title={editing ? `Edit ${editing.name}` : 'New academic session'}
            description={editing ? 'Its dates can be made longer at any time; they cannot be shortened past days whose registers are already marked.' : undefined}
          />
          <CardBody>
            <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
              {formError && (
                <div
                  role="alert"
                  className="flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
                >
                  <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                  <span>{formError}</span>
                </div>
              )}

              <div className="grid gap-4 sm:grid-cols-3">
                <Input
                  label="Name"
                  required
                  placeholder="2026-2027"
                  error={errors.name?.message}
                  {...register('name')}
                />
                <Input
                  label="Start date"
                  type="date"
                  required
                  error={errors.startDate?.message}
                  {...register('startDate')}
                />
                <Input
                  label="End date"
                  type="date"
                  required
                  error={errors.endDate?.message}
                  {...register('endDate')}
                />
              </div>

              <div className="flex justify-end gap-3">
                <Button type="button" variant="secondary" onClick={closeForm}>
                  Cancel
                </Button>
                <Button type="submit" isLoading={isSubmitting} saved={button.saved}>
                  {editing ? 'Save changes' : 'Add session'}
                </Button>
              </div>
            </form>
          </CardBody>
        </Card>
      )}

      <Card>
        <CardBody className="p-0">
          {isPending && <TableSkeleton rows={3} columns={4} />}

          {isError && (
            <ErrorState
              message={error instanceof ApiError ? error.message : 'An unexpected error occurred.'}
              onRetry={() => void refetch()}
            />
          )}

          {data && data.length === 0 && (
            <EmptyState
              icon={<CalendarRange className="size-6" aria-hidden="true" />}
              title="No academic sessions yet"
              description="Create one so attendance and fees have a year to belong to."
              action={<Button onClick={openCreate}>Add session</Button>}
            />
          )}

          {data && data.length > 0 && (
            <ul className="divide-y divide-ink-200">
              {data.map((session) => (
                <li key={session.id} className="flex flex-wrap items-center gap-3 px-5 py-4">
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2">
                      <p className="truncate text-sm font-medium text-ink-900">{session.name}</p>
                      {session.current && (
                        <Badge tone="success" withDot>
                          Current
                        </Badge>
                      )}
                    </div>
                    <p className="mt-0.5 text-xs text-ink-500">
                      {showDate(session.startDate)} to {showDate(session.endDate)}
                    </p>
                  </div>

                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => openEdit(session)}
                    leftIcon={<Pencil className="size-3.5" aria-hidden="true" />}
                    aria-label={`Edit ${session.name}`}
                  >
                    Edit
                  </Button>
                  {!session.current && (
                    <Button
                      variant="secondary"
                      size="sm"
                      onClick={() => void onSetCurrent(session)}
                      isLoading={setCurrentMutation.isPending}
                    >
                      Make current
                    </Button>
                  )}
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}
