import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import {
  fetchAdminAccess,
  saveAdminAccess,
  type AdminAccessAdmin,
  type AdminAccessPage as AdminAccessData,
  type AdminFeatureId,
  type FeesLevelId,
} from '@/api/endpoints/adminAccess'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { cn } from '@/lib/cn'
import { useSaved } from '@/lib/useSaved'

const BASICS = 'Always on: the dashboard, notices, your own leave, student attendance, and the read-only student, staff, class and timetable lists.'

const FEES_ORDER: FeesLevelId[] = ['NONE', 'VIEW', 'COLLECT', 'SETUP']

function errorText(err: unknown, fallback: string) {
  return err instanceof ApiError ? err.message : fallback
}

/** What an admin has, in a few words, for the list. */
export function summary(admin: AdminAccessAdmin, total: number): string {
  if (admin.everything) return 'Everything'
  const count = admin.features.length + (admin.feesLevel === 'NONE' ? 0 : 1)
  return count === 0 ? 'Only the basics' : `${count} of ${total} features`
}

/**
 * Administration › Admin access (owner, 2026-11-30): the principal chooses which features each school admin may
 * use. Fees has levels (view, collect, change setup); every other feature is on or off. The server refuses what is
 * switched off, and the admin's menu hides it; a change applies from the admin's next page load. The principal
 * only (role:manage); the server checks.
 */
export function AdminAccessPage() {
  return (
    <PageContainer>
      <PageHeader title="Admin access" description="Choose which features each school admin may use." />
      <AdminAccessPanel queryKey={['admin-access']} load={fetchAdminAccess} save={saveAdminAccess} />
    </PageContainer>
  )
}

type SaveFn = (adminId: string, features: AdminFeatureId[], fees: FeesLevelId) => Promise<AdminAccessAdmin>

/**
 * The admins and their switches. The principal's page and the Super Admin's fallback on a school's page are this
 * same panel; they differ only in where the admins come from and where a change is sent.
 */
export function AdminAccessPanel({ queryKey, load, save }: {
  queryKey: readonly unknown[]
  load: () => Promise<AdminAccessData>
  save: SaveFn
}) {
  const query = useQuery({ queryKey, queryFn: load })
  const [chosen, setChosen] = useState<string | null>(null)

  if (query.isPending) return <Skeleton className="h-96 w-full" />
  if (query.isError) return <ErrorState message={errorText(query.error, 'The admins could not be loaded.')} onRetry={() => void query.refetch()} />
  if (query.data.admins.length === 0) {
    return <EmptyState title="No school admin accounts" description="A school admin account is made when the school is set up." />
  }
  return <Editor data={query.data} chosenId={chosen} onChoose={setChosen} queryKey={queryKey} save={save} />
}

function Editor({ data, chosenId, onChoose, queryKey, save }: {
  data: AdminAccessData
  chosenId: string | null
  onChoose: (id: string) => void
  queryKey: readonly unknown[]
  save: SaveFn
}) {
  const confirm = useConfirm()
  const [dirty, setDirty] = useState(false)
  const admin = data.admins.find((a) => a.id === chosenId) ?? data.admins[0]!

  async function pick(id: string) {
    if (id === admin.id) return
    if (dirty && !(await confirm({
      title: 'Leave without saving?',
      description: `The changes for ${admin.name} are not saved yet.`,
      confirmLabel: 'Leave without saving',
    }))) return
    setDirty(false)
    onChoose(id)
  }

  return (
    <div className={data.admins.length > 1 ? 'grid gap-6 lg:grid-cols-[18rem_minmax(0,1fr)]' : 'max-w-3xl'}>
      {data.admins.length > 1 && (
        <Card className="h-fit">
          <CardHeader title="School admins" />
          <CardBody>
            <ul className="space-y-1" aria-label="School admins">
              {data.admins.map((a) => (
                <li key={a.id}>
                  <button
                    type="button"
                    aria-current={a.id === admin.id}
                    onClick={() => void pick(a.id)}
                    className={cn('w-full rounded-lg px-3 py-2 text-left',
                      a.id === admin.id ? 'bg-brand-50 ring-1 ring-brand-200' : 'hover:bg-ink-50')}
                  >
                    <span className="block text-sm font-medium text-ink-900">{a.name}</span>
                    <span className="block truncate text-xs text-ink-500">{a.email}</span>
                    <span className="mt-1 block text-xs text-ink-600">{summary(a, data.switches.length + 1)}</span>
                  </button>
                </li>
              ))}
            </ul>
          </CardBody>
        </Card>
      )}
      {/* Keyed by the admin and what is saved, so the form always starts from what is saved. */}
      <AdminForm key={`${admin.id}:${admin.feesLevel}:${admin.features.join()}`} data={data} admin={admin} onDirty={setDirty}
        queryKey={queryKey} saveAccess={save} />
    </div>
  )
}

function AdminForm({ data, admin, onDirty, queryKey, saveAccess }: {
  data: AdminAccessData
  admin: AdminAccessAdmin
  onDirty: (dirty: boolean) => void
  queryKey: readonly unknown[]
  saveAccess: SaveFn
}) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const button = useSaved()
  const [features, setFeatures] = useState<AdminFeatureId[]>(admin.features)
  const [fees, setFees] = useState<FeesLevelId>(admin.feesLevel)
  const [error, setError] = useState<string | null>(null)

  const changed = fees !== admin.feesLevel || [...features].sort().join() !== [...admin.features].sort().join()
  const set = (nextFeatures: AdminFeatureId[], nextFees: FeesLevelId) => {
    setFeatures(nextFeatures)
    setFees(nextFees)
    onDirty(nextFees !== admin.feesLevel || [...nextFeatures].sort().join() !== [...admin.features].sort().join())
  }

  const save = useMutation({
    mutationFn: () => saveAccess(admin.id, features, fees),
    onSuccess: (saved) => {
      queryClient.setQueryData<AdminAccessData>(queryKey, (page) =>
        page && { ...page, admins: page.admins.map((a) => (a.id === saved.id ? saved : a)) })
      onDirty(false)
      button.markSaved()
      toast.success(`${admin.name}'s access is saved. It applies from their next page load.`)
    },
    onError: (err) => setError(errorText(err, 'The access could not be saved.')),
  })

  /** What this save takes away from the admin: a feature turned off, or Fees lowered. */
  function takenAway(): string[] {
    const lost = data.switches.filter((s) => admin.features.includes(s.id) && !features.includes(s.id)).map((s) => s.label)
    if (FEES_ORDER.indexOf(fees) < FEES_ORDER.indexOf(admin.feesLevel)) lost.push('Fees (a lower level)')
    return lost
  }

  async function onSave() {
    setError(null)
    const lost = takenAway()
    if (lost.length > 0 && !(await confirm({
      title: `Take away access from ${admin.name}?`,
      description: `${admin.name} will no longer be able to use: ${lost.join(', ')}.`,
      confirmLabel: 'Save',
      tone: 'danger',
    }))) return
    save.mutate()
  }

  const toggle = (id: AdminFeatureId, on: boolean) =>
    set(on ? [...features, id] : features.filter((f) => f !== id), fees)

  return (
    <div className="space-y-4">
      {!admin.active && (
        <Alert tone="warning">{admin.name} cannot sign in at present. What you choose here applies when they can.</Alert>
      )}
      {error && <Alert tone="danger">{error}</Alert>}

      <Card>
        <CardHeader
          title={admin.name}
          description={admin.email}
          action={admin.everything ? <Badge tone="brand">Everything</Badge> : undefined}
        />
        <CardBody className="space-y-6">
          <fieldset>
            <legend className="mb-1 text-sm font-semibold text-ink-900">Fees</legend>
            <p className="mb-2 text-xs text-ink-600">Each level includes the one before it.</p>
            <div role="radiogroup" aria-label="Fees" className="grid gap-2 sm:grid-cols-2">
              {data.feesLevels.map((level) => {
                const on = fees === level.id
                return (
                  <button
                    key={level.id}
                    type="button"
                    role="radio"
                    aria-checked={on}
                    onClick={() => set(features, level.id)}
                    className={cn('rounded-lg border p-3 text-left',
                      on ? 'border-brand-500 bg-brand-50 ring-1 ring-brand-500' : 'border-ink-200 hover:border-ink-300')}
                  >
                    <span className="block text-sm font-semibold text-ink-900">{level.label}</span>
                    <span className="mt-0.5 block text-xs text-ink-600">{level.description}</span>
                  </button>
                )
              })}
            </div>
          </fieldset>

          <fieldset>
            <legend className="mb-2 text-sm font-semibold text-ink-900">Other features</legend>
            <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200">
              {data.switches.map((s) => {
                const on = features.includes(s.id)
                return (
                  <li key={s.id}>
                    <label className="flex cursor-pointer items-start justify-between gap-4 px-4 py-3">
                      <span>
                        <span className="block text-sm font-medium text-ink-900">{s.label}</span>
                        <span className="block text-xs text-ink-600">{s.description}</span>
                      </span>
                      <input
                        type="checkbox"
                        role="switch"
                        aria-label={s.label}
                        checked={on}
                        onChange={(e) => toggle(s.id, e.target.checked)}
                        className="mt-1 size-5 shrink-0"
                      />
                    </label>
                  </li>
                )
              })}
            </ul>
          </fieldset>

          <p className="text-xs text-ink-600">{BASICS}</p>

          <div className="flex items-center justify-end gap-3 border-t border-ink-100 pt-4">
            {changed && <span className="text-xs text-warning-700">Not saved yet</span>}
            <Button onClick={() => void onSave()} isLoading={save.isPending} saved={button.saved} disabled={!changed}>
              Save
            </Button>
          </div>
        </CardBody>
      </Card>
    </div>
  )
}
