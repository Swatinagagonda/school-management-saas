import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { IndianRupee } from 'lucide-react'
import { useId, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import {
  changeSchoolPlan,
  extendTrial,
  fetchPlatformPlans,
  fetchPlatformSchool,
  markTestSchool,
  previewTrial,
  reactivateSchool,
  saveSchoolNotes,
  suspendSchool,
} from '@/api/endpoints/platform'
import { fetchPlatformAdminAccess, savePlatformAdminAccess } from '@/api/endpoints/adminAccess'
import type { PlatformSchoolDetail } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useToast } from '@/components/ui/ToastProvider'
import { AdminAccessPanel } from '@/features/adminaccess/AdminAccessPage'
import { day, daysWords, months, PHASE_LABELS, PHASE_TONES, rupees, whenTime } from './labels'

/** Super Admin, one school (2026-11-07): its dates, the changes the Super Admin makes, notes, payments, history. */
export function PlatformSchoolPage() {
  const { id = '' } = useParams()
  const query = useQuery({ queryKey: ['platform', 'school', id], queryFn: () => fetchPlatformSchool(id) })

  if (query.isPending) return <PageContainer><Skeleton className="h-96 w-full" /></PageContainer>
  if (query.isError) {
    return (
      <PageContainer>
        <ErrorState message={query.error instanceof ApiError ? query.error.message : 'The school could not be loaded.'}
          onRetry={() => void query.refetch()} />
      </PageContainer>
    )
  }
  const d = query.data
  const s = d.school

  return (
    <PageContainer>
      <PageHeader
        title={s.name}
        description={`${s.schoolId} · ${s.planName}${s.test ? ' · test school' : ''}`}
        action={
          <Link to={`/platform/payments/record?school=${s.id}`}
            className="inline-flex min-h-10 items-center gap-2 rounded-lg bg-brand-600 px-4 text-sm font-medium text-white hover:bg-brand-700">
            <IndianRupee className="size-4" aria-hidden="true" /> Record payment
          </Link>
        }
      />
      <div className="space-y-6">
        <Card>
          <CardHeader title="Subscription" action={<Badge tone={PHASE_TONES[s.phase]}>{PHASE_LABELS[s.phase]}</Badge>} />
          <CardBody>
            <dl className="grid gap-x-6 gap-y-3 text-sm sm:grid-cols-2">
              <Field label="Plan" value={s.planName} />
              <Field label="Trial ends" value={day(s.trialEndsOn)} />
              <Field label="Paid until" value={day(s.paidUntil)} />
              <Field label="Ends" value={s.daysLeft == null ? '—' : daysWords(s.daysLeft)} />
              <Field label="Read-only from" value={day(d.readOnlyFrom)} />
              <Field label="Students" value={String(s.students)} />
              <Field label="Admin email" value={s.adminEmail ?? '—'} />
              <Field label="Phone" value={d.phone ?? '—'} />
              <Field label="City" value={d.city ?? '—'} />
              <Field label="Registered" value={whenTime(d.registeredAt)} />
              <Field label="Last sign-in" value={whenTime(s.lastLogin)} />
            </dl>
          </CardBody>
        </Card>
        <Actions detail={d} />
        <Notes detail={d} />
        <Card>
          <CardHeader title="Payments" />
          <CardBody className="p-0">
            {d.payments.length === 0 ? (
              <p className="px-4 py-4 text-sm text-ink-500 sm:px-6">No payments recorded yet.</p>
            ) : (
              <ul className="divide-y divide-ink-200">
                {d.payments.map((p) => (
                  <li key={p.id} className="px-4 py-3 text-sm sm:px-6">
                    <p className="font-medium text-ink-900">{rupees(p.amount)} · {p.method === 'UPI' ? 'UPI' : 'Bank'} · {p.reference}</p>
                    <p className="text-xs text-ink-500">
                      {day(p.paidOn)} · {p.planName} for {months(p.periodMonths)} · paid until {day(p.paidUntil)}
                      {p.recordedBy && ` · by ${p.recordedBy}`}
                    </p>
                  </li>
                ))}
              </ul>
            )}
          </CardBody>
        </Card>
        {/* The fallback for a school with no principal yet (owner, 2026-11-30): the same switches the principal has. */}
        <section aria-labelledby="platform-admin-access">
          <h2 id="platform-admin-access" className="text-base font-semibold text-ink-900">Admin access</h2>
          <p className="mb-3 mt-0.5 text-sm text-ink-600">
            Which features each of this school's admins may use. The school's principal decides this; use it when the school has no
            principal yet.
          </p>
          <AdminAccessPanel
            queryKey={['platform', 'school', id, 'admin-access']}
            load={() => fetchPlatformAdminAccess(id)}
            save={(adminId, features, fees) => savePlatformAdminAccess(id, adminId, features, fees)}
          />
        </section>
        <Card>
          <CardHeader title="History" description="Every change, with who made it and when." />
          <CardBody className="p-0">
            {d.history.length === 0 ? (
              <p className="px-4 py-4 text-sm text-ink-500 sm:px-6">No changes yet.</p>
            ) : (
              <ul className="divide-y divide-ink-200">
                {d.history.map((h, i) => (
                  <li key={`${h.doneAt}-${i}`} className="px-4 py-3 text-sm sm:px-6">
                    <p className="text-ink-900">{h.detail}</p>
                    <p className="text-xs text-ink-500">{whenTime(h.doneAt)}{h.doneBy && ` · ${h.doneBy}`}</p>
                  </li>
                ))}
              </ul>
            )}
          </CardBody>
        </Card>
      </div>
    </PageContainer>
  )
}

function Field({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <dt className="text-xs text-ink-500">{label}</dt>
      <dd className="text-ink-900">{value}</dd>
    </div>
  )
}

function useSchoolUpdate(id: string) {
  const queryClient = useQueryClient()
  return (detail: PlatformSchoolDetail) => {
    queryClient.setQueryData(['platform', 'school', id], detail)
    void queryClient.invalidateQueries({ queryKey: ['platform', 'schools'] })
    void queryClient.invalidateQueries({ queryKey: ['platform', 'ending-soon'] })
  }
}

function Actions({ detail }: { detail: PlatformSchoolDetail }) {
  const id = useId()
  const s = detail.school
  const toast = useToast()
  const confirm = useConfirm()
  const updated = useSchoolUpdate(s.id)
  const [days, setDays] = useState('14')
  const [plan, setPlan] = useState(s.planCode)
  const [reason, setReason] = useState('')
  const n = Number(days)
  const daysOk = /^\d+$/.test(days) && n >= 1 && n <= 365
  const preview = useQuery({
    queryKey: ['platform', 'trial-preview', s.id, n],
    queryFn: () => previewTrial(s.id, n),
    enabled: daysOk,
  })
  const plans = useQuery({ queryKey: ['platform', 'plans'], queryFn: fetchPlatformPlans })
  const fail = (e: unknown) => toast.error(e instanceof ApiError ? e.message : 'That did not work.')
  const trial = useMutation({ mutationFn: () => extendTrial(s.id, n), onSuccess: (d) => { updated(d); toast.success('Trial saved.') }, onError: fail })
  const changePlan = useMutation({ mutationFn: () => changeSchoolPlan(s.id, plan), onSuccess: (d) => { updated(d); toast.success('Plan changed.') }, onError: fail })
  const suspend = useMutation({ mutationFn: () => suspendSchool(s.id, reason), onSuccess: (d) => { updated(d); setReason(''); toast.success('School suspended.') }, onError: fail })
  const reactivate = useMutation({ mutationFn: () => reactivateSchool(s.id), onSuccess: (d) => { updated(d); toast.success('School reactivated.') }, onError: fail })
  const testFlag = useMutation({ mutationFn: (test: boolean) => markTestSchool(s.id, test), onSuccess: updated, onError: fail })
  const suspended = s.phase === 'SUSPENDED'

  return (
    <Card>
      <CardHeader title="Actions" />
      <CardBody className="space-y-6">
        <div>
          <label htmlFor={`${id}-days`} className="mb-1.5 block text-sm font-medium text-ink-700">Give or extend a trial by</label>
          <div className="flex flex-wrap items-center gap-2">
            <input id={`${id}-days`} inputMode="numeric" className={`${fieldStyles} max-w-24`} value={days}
              onChange={(e) => setDays(e.target.value.trim())} aria-describedby={`${id}-days-new`} />
            <span className="text-sm text-ink-700">days</span>
            <Button size="sm" variant="secondary" disabled={!daysOk || suspended} isLoading={trial.isPending} onClick={() => trial.mutate()}>
              Save trial
            </Button>
          </div>
          <p id={`${id}-days-new`} className="mt-1 text-xs text-ink-500">
            {daysOk ? (preview.data ? `New trial end: ${day(preview.data.newEnd)}` : '…') : 'A whole number of days, 1 to 365.'}
          </p>
        </div>

        <div>
          <label htmlFor={`${id}-plan`} className="mb-1.5 block text-sm font-medium text-ink-700">Plan</label>
          <div className="flex flex-wrap items-center gap-2">
            <select id={`${id}-plan`} className={`${fieldStyles} max-w-56`} value={plan} onChange={(e) => setPlan(e.target.value)}>
              {(plans.data ?? []).map((p) => <option key={p.code} value={p.code}>{p.name}</option>)}
            </select>
            <Button size="sm" variant="secondary" disabled={plan === s.planCode} isLoading={changePlan.isPending} onClick={() => changePlan.mutate()}>
              Change plan
            </Button>
          </div>
          <p className="mt-1 text-xs text-ink-500">For a paid plan, use Record payment: it changes the plan and the paid-until date together.</p>
        </div>

        <div>
          {suspended ? (
            <Button variant="secondary" isLoading={reactivate.isPending} onClick={() => reactivate.mutate()}>Reactivate</Button>
          ) : (
            <>
              <label htmlFor={`${id}-reason`} className="mb-1.5 block text-sm font-medium text-ink-700">Suspend (nobody in the school can sign in)</label>
              <div className="flex flex-wrap items-center gap-2">
                <input id={`${id}-reason`} className={`${fieldStyles} max-w-80`} placeholder="Reason (optional)" maxLength={300}
                  value={reason} onChange={(e) => setReason(e.target.value)} />
                <Button size="sm" variant="danger" isLoading={suspend.isPending}
                  onClick={async () => {
                    if (await confirm({ title: `Suspend ${s.name}?`, description: 'Nobody in the school can sign in until you reactivate it. Nothing is deleted.', confirmLabel: 'Suspend', tone: 'danger' })) suspend.mutate()
                  }}>
                  Suspend
                </Button>
              </div>
            </>
          )}
        </div>

        <label className="flex items-center gap-2 text-sm text-ink-700">
          <input type="checkbox" className="size-4 rounded border-ink-300" checked={s.test} disabled={testFlag.isPending}
            onChange={(e) => testFlag.mutate(e.target.checked)} />
          Test school (hidden from the list by default)
        </label>
      </CardBody>
    </Card>
  )
}

function Notes({ detail }: { detail: PlatformSchoolDetail }) {
  const id = useId()
  const toast = useToast()
  const updated = useSchoolUpdate(detail.school.id)
  const [text, setText] = useState<string | null>(null)
  const value = text ?? detail.notes ?? ''
  const save = useMutation({
    mutationFn: () => saveSchoolNotes(detail.school.id, value),
    onSuccess: (d) => { updated(d); setText(null); toast.success('Notes saved.') },
    onError: (e) => toast.error(e instanceof ApiError ? e.message : 'The notes could not be saved.'),
  })
  return (
    <Card>
      <CardHeader title="Notes" description="Only you see these." />
      <CardBody className="space-y-2">
        <label htmlFor={`${id}-notes`} className="sr-only">Notes</label>
        <textarea id={`${id}-notes`} rows={4} maxLength={5000} className={fieldStyles} value={value}
          onChange={(e) => setText(e.target.value)} />
        <div className="flex justify-end">
          <Button size="sm" disabled={text == null} isLoading={save.isPending} onClick={() => save.mutate()}>Save notes</Button>
        </div>
      </CardBody>
    </Card>
  )
}
