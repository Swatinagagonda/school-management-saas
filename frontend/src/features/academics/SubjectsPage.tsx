import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, BookOpen, Plus } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import {
  createSubject,
  deleteSubject,
  fetchSubjects,
  updateSubject,
} from '@/api/endpoints/academics'
import type { SubjectResponse, SubjectType } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { useSaved } from '@/lib/useSaved'

const schema = z.object({
  name: z.string().min(1, 'Subject name is required').max(100),
  code: z
    .string()
    .min(1, 'Code is required')
    .max(20)
    .regex(/^[A-Za-z0-9_-]+$/, 'Letters, digits, hyphens and underscores only'),
  subjectType: z.enum(['CORE', 'ELECTIVE', 'ACTIVITY']),
})

type FormValues = z.infer<typeof schema>

const TYPE_LABELS: Record<SubjectType, string> = {
  CORE: 'Core',
  ELECTIVE: 'Elective',
  ACTIVITY: 'Activity',
}

const TYPE_TONES: Record<SubjectType, 'brand' | 'neutral' | 'success'> = {
  CORE: 'brand',
  ELECTIVE: 'neutral',
  ACTIVITY: 'success',
}

/**
 * The school's catalogue of subjects.
 *
 * A subject here is just the definition. What a particular class studies, and
 * for how many marks, is set per class on the curriculum screen -- the same
 * subject can carry different mark schemes in different years.
 */
export function SubjectsPage() {
  const confirm = useConfirm()
  const button = useSaved()
  const toast = useToast()
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canManage = can('academics:manage')

  const [editing, setEditing] = useState<SubjectResponse | null>(null)
  const [showForm, setShowForm] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)

  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['academics', 'subjects'],
    queryFn: fetchSubjects,
  })

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<FormValues>({ resolver: zodResolver(schema) })

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['academics'] })
  }

  const save = useMutation({
    mutationFn: (values: FormValues) =>
      editing ? updateSubject(editing.id, values) : createSubject(values),
    onSuccess: () => {
      invalidate()
      button.markSavedThen(() => {
        setShowForm(false)
        setEditing(null)
      })
    },
  })

  const remove = useMutation({ mutationFn: deleteSubject, onSuccess: invalidate })

  function openCreate() {
    button.finishNow()
    setEditing(null)
    setFormError(null)
    reset({ name: '', code: '', subjectType: 'CORE' })
    setShowForm(true)
  }

  function openEdit(subject: SubjectResponse) {
    button.finishNow()
    setEditing(subject)
    setFormError(null)
    reset({ name: subject.name, code: subject.code, subjectType: subject.subjectType })
    setShowForm(true)
  }

  async function onSubmit(values: FormValues) {
    setFormError(null)
    try {
      await save.mutateAsync(values)
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Could not save this subject.')
    }
  }

  async function onDelete(subject: SubjectResponse) {
    const confirmed = await confirm({
      title: `Delete ${subject.name}?`,
      description: 'This cannot be undone.',
      confirmLabel: 'Delete subject',
      tone: 'danger',
    })
    if (!confirmed) return

    try {
      await remove.mutateAsync(subject.id)
      toast.success(`${subject.name} deleted.`)
    } catch (err) {
      // Refused while any class studies it; the server says which situation.
      toast.error(err instanceof ApiError ? err.message : 'Could not delete this subject.')
    }
  }

  return (
    <PageContainer>
      <PageHeader
        title="Subjects"
        description="Every subject your school teaches. Add them to a class from its Subjects & teachers page."
        action={
          canManage ? (
            <Button onClick={openCreate} leftIcon={<Plus className="size-4" aria-hidden="true" />}>
              Add subject
            </Button>
          ) : undefined
        }
      />

      {showForm && (
        <Card className="mb-6">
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
                <Input label="Name" required error={errors.name?.message} {...register('name')} />
                <Input
                  label="Code"
                  required
                  hint="Saved in uppercase, e.g. MATH"
                  error={errors.code?.message}
                  {...register('code')}
                />
                <div className="space-y-1.5">
                  <label htmlFor="subjectType" className="block text-sm font-medium text-ink-700">
                    Type
                  </label>
                  <select
                    id="subjectType"
                    className={fieldStyles}
                    {...register('subjectType')}
                  >
                    <option value="CORE">Core</option>
                    <option value="ELECTIVE">Elective</option>
                    <option value="ACTIVITY">Activity</option>
                  </select>
                  <p className="text-xs text-ink-500">Activities are not examined.</p>
                </div>
              </div>

              <div className="flex justify-end gap-3">
                <Button type="button" variant="secondary" onClick={() => setShowForm(false)}>
                  Cancel
                </Button>
                <Button type="submit" isLoading={save.isPending} saved={button.saved}>
                  {editing ? 'Save changes' : 'Add subject'}
                </Button>
              </div>
            </form>
          </CardBody>
        </Card>
      )}

      <Card>
        <CardBody className="p-0">
          {isPending && <TableSkeleton rows={4} columns={3} />}

          {isError && (
            <ErrorState
              message={error instanceof ApiError ? error.message : 'An unexpected error occurred.'}
              onRetry={() => void refetch()}
            />
          )}

          {data && data.length === 0 && (
            <EmptyState
              icon={<BookOpen className="size-6" aria-hidden="true" />}
              title="No subjects yet"
              description="Add the subjects your school teaches, then build each class's curriculum."
              action={canManage ? <Button onClick={openCreate}>Add subject</Button> : undefined}
            />
          )}

          {data && data.length > 0 && (
            <ul className="divide-y divide-ink-200">
              {data.map((subject) => (
                <li key={subject.id} className="flex flex-wrap items-center gap-3 px-5 py-4">
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2">
                      <p className="truncate text-sm font-medium text-ink-900">{subject.name}</p>
                      <Badge tone={TYPE_TONES[subject.subjectType]}>
                        {TYPE_LABELS[subject.subjectType]}
                      </Badge>
                    </div>
                    <p className="mt-0.5 text-xs text-ink-500">
                      {subject.code} ·{' '}
                      {subject.classCount === 0
                        ? 'not in any curriculum'
                        : `studied by ${subject.classCount} class${subject.classCount === 1 ? '' : 'es'}`}
                    </p>
                  </div>

                  {canManage && (
                    <div className="flex gap-2">
                      <Button variant="secondary" size="sm" onClick={() => openEdit(subject)}>
                        Edit
                      </Button>
                      <Button variant="dangerGhost" size="sm" onClick={() => void onDelete(subject)}>
                        Delete
                      </Button>
                    </div>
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
