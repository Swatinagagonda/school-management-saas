import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, Building2, Plus, Star } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { ApiError } from '@/api/client'
import {
  createCampus,
  deactivateCampus,
  fetchCampuses,
  updateCampus,
} from '@/api/endpoints/schoolAdmin'
import type { Campus } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { showPhone } from '@/lib/phone'
import { useSaved } from '@/lib/useSaved'

const schema = z.object({
  name: z.string().min(1, 'Campus name is required').max(120),
  code: z
    .string()
    .min(1, 'Code is required')
    .max(20)
    .regex(/^[A-Z0-9_-]+$/, 'Uppercase letters, digits, hyphens and underscores only'),
  address: z.string().max(500),
  city: z.string().max(100),
  phone: z.string().max(30),
  email: z.string().email('Enter a valid email address').max(255).or(z.literal('')),
  primary: z.boolean(),
})

type FormValues = z.infer<typeof schema>

export function CampusesPage() {
  const confirm = useConfirm()
  const button = useSaved()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [editing, setEditing] = useState<Campus | null>(null)
  const [showForm, setShowForm] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)

  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['settings', 'campuses'],
    queryFn: fetchCampuses,
  })

  const {
    register,
    handleSubmit,
    reset,
    setValue,
    watch,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({ resolver: zodResolver(schema) })

  function openCreate() {
    button.finishNow()
    setEditing(null)
    setFormError(null)
    reset({ name: '', code: '', address: '', city: '', phone: '', email: '', primary: false })
    setShowForm(true)
  }

  function openEdit(campus: Campus) {
    button.finishNow()
    setEditing(campus)
    setFormError(null)
    reset({
      name: campus.name,
      code: campus.code,
      address: campus.address ?? '',
      city: campus.city ?? '',
      phone: campus.phone ?? '',
      email: campus.email ?? '',
      primary: campus.primary,
    })
    setShowForm(true)
  }

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['settings', 'campuses'] })
    void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }

  const saveMutation = useMutation({
    mutationFn: (values: FormValues) => {
      const payload = {
        name: values.name,
        code: values.code,
        address: values.address || undefined,
        city: values.city || undefined,
        phone: values.phone || undefined,
        email: values.email || undefined,
        primary: values.primary,
      }
      return editing ? updateCampus(editing.id, payload) : createCampus(payload)
    },
    onSuccess: () => {
      invalidate()
      button.markSavedThen(() => {
        setShowForm(false)
        setEditing(null)
      })
    },
  })

  const deactivateMutation = useMutation({
    mutationFn: deactivateCampus,
    onSuccess: invalidate,
  })

  async function onSubmit(values: FormValues) {
    setFormError(null)
    try {
      await saveMutation.mutateAsync(values)
    } catch (err) {
      // A plan-limit refusal is a 402, not a validation error, so it belongs
      // at the top of the form rather than beside a field.
      setFormError(err instanceof ApiError ? err.message : 'Could not save this campus.')
    }
  }

  async function onDeactivate(campus: Campus) {
    const confirmed = await confirm({
      title: `Deactivate ${campus.name}?`,
      description: 'It stays on existing records but can no longer be selected.',
      confirmLabel: 'Deactivate',
      tone: 'danger',
    })
    if (!confirmed) return

    try {
      await deactivateMutation.mutateAsync(campus.id)
      toast.success(`${campus.name} deactivated.`)
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not deactivate this campus.')
    }
  }

  return (
    <PageContainer>
      <PageHeader
        title="Campuses"
        description="Every student and staff member belongs to a campus."
        action={
          <Button onClick={openCreate} leftIcon={<Plus className="size-4" aria-hidden="true" />}>
            Add campus
          </Button>
        }
      />

      {showForm && (
        <Card className="mb-6">
          <CardHeader title={editing ? `Edit ${editing.name}` : 'New campus'} />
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

              <div className="grid gap-4 sm:grid-cols-2">
                <Input label="Name" required error={errors.name?.message} {...register('name')} />
                <Input
                  label="Code"
                  required
                  hint="Short identifier, e.g. MAIN"
                  error={errors.code?.message}
                  {...register('code')}
                />
                <div className="sm:col-span-2">
                  <Input label="Address" error={errors.address?.message} {...register('address')} />
                </div>
                <Input label="City" error={errors.city?.message} {...register('city')} />
                <Input label="Phone" error={errors.phone?.message} {...register('phone')} />
                <div className="sm:col-span-2">
                  <Input label="Email" type="email" error={errors.email?.message} {...register('email')} />
                </div>
              </div>

              <label className="flex items-center gap-2.5 text-sm text-ink-700">
                <input
                  type="checkbox"
                  className="size-4 rounded border-ink-300 text-brand-600"
                  checked={watch('primary') ?? false}
                  onChange={(e) => setValue('primary', e.target.checked, { shouldDirty: true })}
                />
                Make this the primary campus
              </label>

              <div className="flex justify-end gap-3">
                <Button type="button" variant="secondary" onClick={() => setShowForm(false)}>
                  Cancel
                </Button>
                <Button type="submit" isLoading={isSubmitting} saved={button.saved}>
                  {editing ? 'Save changes' : 'Add campus'}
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
              icon={<Building2 className="size-6" aria-hidden="true" />}
              title="No campuses yet"
              description="Add your first campus to start admitting students."
              action={<Button onClick={openCreate}>Add campus</Button>}
            />
          )}

          {data && data.length > 0 && (
            <ul className="divide-y divide-ink-200">
              {data.map((campus) => (
                <li key={campus.id} className="flex flex-wrap items-center gap-3 px-5 py-4">
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2">
                      <p className="truncate text-sm font-medium text-ink-900">{campus.name}</p>
                      {campus.primary && (
                        <Badge tone="brand">
                          <Star className="size-3" aria-hidden="true" />
                          Primary
                        </Badge>
                      )}
                      {!campus.active && <Badge tone="neutral">Inactive</Badge>}
                    </div>
                    <p className="mt-0.5 text-xs text-ink-500">
                      {campus.code}
                      {campus.city ? ` · ${campus.city}` : ''}
                      {campus.phone ? ` · ${showPhone(campus.phone)}` : ''}
                    </p>
                  </div>

                  <div className="flex gap-2">
                    <Button variant="secondary" size="sm" onClick={() => openEdit(campus)}>
                      Edit
                    </Button>
                    {!campus.primary && campus.active && (
                      <Button variant="ghost" size="sm" onClick={() => void onDeactivate(campus)}>
                        Deactivate
                      </Button>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}
