import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, Search } from 'lucide-react'
import { useId, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchPlatformPlans, fetchPlatformSchool, fetchPlatformSchools, previewPayment, recordPayment } from '@/api/endpoints/platform'
import type { PlatformPaymentRow, PlatformSchoolRow } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { StepGuide, type GuideStep } from '@/components/ui/StepGuide'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { localToday } from '@/lib/dates'
import { day, months, PERIODS, PHASE_LABELS, PHASE_TONES, rupees } from './labels'

type Step = 'school' | 'plan' | 'amount' | 'check' | 'done'
const ORDER: Step[] = ['school', 'plan', 'amount', 'check', 'done']
const LABELS: Record<Step, string> = {
  school: 'Find school',
  plan: 'Plan and period',
  amount: 'Amount and reference',
  check: 'Check and confirm',
  done: 'Done',
}

/**
 * Record a payment and activate the school, as ONE guided job (owner,
 * 2026-11-07): find the school, choose the plan and period, enter what was
 * received, check the new paid-until date, confirm. The payment and the
 * activation are saved together, so there is nothing to do twice.
 */
export function RecordPaymentPage() {
  const [params, setParams] = useSearchParams()
  const queryClient = useQueryClient()
  const [picked, setSchool] = useState<PlatformSchoolRow | null>(null)
  const [chosenPlan, setPlanCode] = useState('')
  const [period, setPeriod] = useState(12)
  const [amount, setAmount] = useState<string | null>(null)
  const [method, setMethod] = useState<'UPI' | 'BANK'>('UPI')
  const [reference, setReference] = useState('')
  const [paidOn, setPaidOn] = useState(localToday())
  const [saved, setSaved] = useState<PlatformPaymentRow | null>(null)

  // Arriving from a school's page: that school, straight to step 2.
  const preset = params.get('school')
  const presetQuery = useQuery({ queryKey: ['platform', 'school', preset], queryFn: () => fetchPlatformSchool(preset!), enabled: Boolean(preset) })
  const school = picked ?? presetQuery.data?.school ?? null
  const planCode = chosenPlan || school?.planCode || ''

  const plans = useQuery({ queryKey: ['platform', 'plans'], queryFn: fetchPlatformPlans })
  const preview = useQuery({
    queryKey: ['platform', 'payment-preview', school?.id, planCode, period],
    queryFn: () => previewPayment(school!.id, planCode, period),
    enabled: Boolean(school && planCode),
  })
  const amountValue = amount ?? preview.data?.suggestedAmount ?? ''
  const amountOk = /^\d+(\.\d{1,2})?$/.test(amountValue.trim())
  const save = useMutation({
    mutationFn: () => recordPayment({
      schoolUuid: school!.id, planCode, periodMonths: period, amount: amountValue.trim(), method,
      reference: reference.trim(), paidOn,
    }),
    onSuccess: (row) => {
      setSaved(row)
      go('done')
      void queryClient.invalidateQueries({ queryKey: ['platform'] })
    },
  })

  const reached = (s: Step) => {
    if (s === 'school') return true
    if (s === 'plan') return Boolean(school)
    if (s === 'amount') return Boolean(school && planCode)
    if (s === 'check') return Boolean(school && planCode && amountOk && reference.trim())
    return Boolean(saved)
  }
  // The step is in the address, so the guide's links and the browser's Back both work.
  const asked = ORDER.find((s) => s === params.get('step')) ?? (school ? 'plan' : 'school')
  const step: Step = saved ? 'done' : asked === 'done' ? 'check' : reached(asked) ? asked : (school ? 'plan' : 'school')
  const link = (s: Step) => {
    const next = new URLSearchParams(params)
    next.set('step', s)
    return `?${next.toString()}`
  }
  function go(s: Step) {
    setParams((current) => {
      const next = new URLSearchParams(current)
      next.set('step', s)
      return next
    })
  }
  const index = ORDER.indexOf(step)
  const steps: GuideStep[] = ORDER.map((s, i) => ({
    label: LABELS[s],
    to: link(s),
    allowed: step !== 'done' && s !== 'done' && reached(s),
    done: i < index,
    current: s === step,
  }))
  const nextStep = ORDER[index + 1]
  const canNext = step !== 'check' && step !== 'done' && nextStep != null && reached(nextStep)

  return (
    <PageContainer>
      <PageHeader title="Record payment" description="Saves the payment and activates the school together." />
      <StepGuide label="Steps to record a payment" steps={steps}
        next={canNext ? { label: `Next: ${LABELS[nextStep!]}`, onClick: () => go(nextStep!) } : undefined} />

      <Card>
        <CardBody className="space-y-4">
          {step === 'school' && <FindSchool picked={school} onPick={(s) => { setSchool(s); setPlanCode(s.planCode); setAmount(null); go('plan') }} />}

          {step === 'plan' && school && (
            <>
              <Picked school={school} />
              <div className="grid gap-4 sm:grid-cols-2">
                <div>
                  <label htmlFor="pay-plan" className="mb-1.5 block text-sm font-medium text-ink-700">Plan</label>
                  <select id="pay-plan" className={fieldStyles} value={planCode} onChange={(e) => { setPlanCode(e.target.value); setAmount(null) }}>
                    {(plans.data ?? []).map((p) => <option key={p.code} value={p.code}>{p.name}</option>)}
                  </select>
                </div>
                <div>
                  <label htmlFor="pay-period" className="mb-1.5 block text-sm font-medium text-ink-700">Period</label>
                  <select id="pay-period" className={fieldStyles} value={period} onChange={(e) => { setPeriod(Number(e.target.value)); setAmount(null) }}>
                    {PERIODS.map((m) => <option key={m} value={m}>{months(m)}</option>)}
                  </select>
                </div>
              </div>
              {preview.data && <p className="text-sm text-ink-700">New paid-until date: <strong>{day(preview.data.newPaidUntil)}</strong></p>}
            </>
          )}

          {step === 'amount' && school && (
            <>
              <Picked school={school} />
              <div className="grid gap-4 sm:grid-cols-2">
                <div>
                  <label htmlFor="pay-amount" className="mb-1.5 block text-sm font-medium text-ink-700">Amount received (₹)</label>
                  <input id="pay-amount" inputMode="decimal" className={fieldStyles} value={amountValue} aria-invalid={!amountOk}
                    onChange={(e) => setAmount(e.target.value)} />
                  <p className="mt-1 text-xs text-ink-500">Filled from the plan's price; change it to what actually arrived.</p>
                </div>
                <div>
                  <label htmlFor="pay-date" className="mb-1.5 block text-sm font-medium text-ink-700">Received on</label>
                  <input id="pay-date" type="date" max={localToday()} className={fieldStyles} value={paidOn} onChange={(e) => setPaidOn(e.target.value)} />
                </div>
              </div>
              <fieldset>
                <legend className="mb-1.5 text-sm font-medium text-ink-700">Paid by</legend>
                <div className="flex gap-4 text-sm">
                  <label className="flex items-center gap-2"><input type="radio" name="pay-method" checked={method === 'UPI'} onChange={() => setMethod('UPI')} /> UPI</label>
                  <label className="flex items-center gap-2"><input type="radio" name="pay-method" checked={method === 'BANK'} onChange={() => setMethod('BANK')} /> Bank transfer</label>
                </div>
              </fieldset>
              <div>
                <label htmlFor="pay-ref" className="mb-1.5 block text-sm font-medium text-ink-700">Payment reference</label>
                <input id="pay-ref" className={fieldStyles} maxLength={100} value={reference} placeholder="UPI transaction ID or bank reference"
                  onChange={(e) => setReference(e.target.value)} />
              </div>
            </>
          )}

          {step === 'check' && school && preview.data && (
            <>
              <dl className="grid gap-x-6 gap-y-3 text-sm sm:grid-cols-2">
                <Line label="School" value={`${school.name} (${school.schoolId})`} />
                <Line label="Plan" value={`${preview.data.planName}, ${months(period)}`} />
                <Line label="Amount" value={rupees(amountValue.trim())} />
                <Line label="Paid by" value={`${method === 'UPI' ? 'UPI' : 'Bank transfer'} · ${reference.trim()}`} />
                <Line label="Received on" value={day(paidOn)} />
                <Line label="Paid until now" value={day(preview.data.currentEnd)} />
              </dl>
              <p className="rounded-lg border border-success-100 bg-success-50 px-3 py-2 text-sm text-success-700">
                New paid-until date: <strong>{day(preview.data.newPaidUntil)}</strong>. The school becomes Active on {preview.data.planName}.
              </p>
              {save.isError && (
                <p role="alert" className="rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm text-danger-700">
                  {save.error instanceof ApiError ? save.error.message : 'The payment could not be saved.'}
                </p>
              )}
              <div className="flex justify-end">
                <Button isLoading={save.isPending} onClick={() => save.mutate()}>Save payment and activate</Button>
              </div>
            </>
          )}

          {step === 'done' && saved && (
            <div className="space-y-3 text-sm">
              <p className="flex items-center gap-2 font-medium text-success-700">
                <CheckCircle2 className="size-5" aria-hidden="true" /> Payment saved. {saved.schoolName} is Active until {day(saved.paidUntil)}.
              </p>
              <p className="text-ink-700">{rupees(saved.amount)} by {saved.method === 'UPI' ? 'UPI' : 'bank transfer'}, reference {saved.reference}.</p>
              <div className="flex flex-wrap gap-2">
                <Link to={`/platform/schools/${saved.schoolUuid}`} className="font-medium text-brand-700 underline">Open the school</Link>
                <span aria-hidden="true">·</span>
                <a href="/platform/payments/record" className="font-medium text-brand-700 underline">Record another</a>
                <span aria-hidden="true">·</span>
                <Link to="/platform/payments" className="font-medium text-brand-700 underline">All payments</Link>
              </div>
            </div>
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}

function Line({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <dt className="text-xs text-ink-500">{label}</dt>
      <dd className="text-ink-900">{value}</dd>
    </div>
  )
}

function Picked({ school }: { school: PlatformSchoolRow }) {
  return (
    <p className="text-sm text-ink-700">
      <strong>{school.name}</strong> <span className="font-mono text-xs">{school.schoolId}</span> ·{' '}
      <Badge tone={PHASE_TONES[school.phase]}>{PHASE_LABELS[school.phase]}</Badge> · paid until {day(school.paidUntil)}
    </p>
  )
}

function FindSchool({ picked, onPick }: { picked: PlatformSchoolRow | null; onPick: (s: PlatformSchoolRow) => void }) {
  const id = useId()
  const [search, setSearch] = useState('')
  const found = useQuery({
    queryKey: ['platform', 'schools', 'find', search],
    queryFn: () => fetchPlatformSchools({ search, hideTest: false }, 0, 8),
    enabled: search.trim().length >= 2,
  })
  return (
    <>
      <label htmlFor={`${id}-find`} className="block text-sm font-medium text-ink-700">Which school paid?</label>
      <div className="relative">
        <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-400" aria-hidden="true" />
        <input id={`${id}-find`} type="search" className={`${fieldStyles} pl-9`} placeholder="School ID, name or admin email"
          value={search} onChange={(e) => setSearch(e.target.value)} autoFocus />
      </div>
      {picked && <p className="text-xs text-ink-500">Chosen: {picked.name} ({picked.schoolId})</p>}
      {(found.data?.content ?? []).length > 0 && (
        <ul className="divide-y divide-ink-200 rounded-lg border border-ink-200">
          {found.data!.content.map((s) => (
            <li key={s.id}>
              <button type="button" className="flex w-full items-center justify-between gap-2 px-3 py-2.5 text-left hover:bg-ink-50" onClick={() => onPick(s)}>
                <span className="min-w-0">
                  <span className="block truncate font-medium text-ink-900">{s.name}</span>
                  <span className="block text-xs text-ink-500"><span className="font-mono">{s.schoolId}</span> · {s.adminEmail ?? '—'}</span>
                </span>
                <Badge tone={PHASE_TONES[s.phase]}>{PHASE_LABELS[s.phase]}</Badge>
              </button>
            </li>
          ))}
        </ul>
      )}
      {search.trim().length >= 2 && found.isSuccess && found.data.content.length === 0 && (
        <p className="text-sm text-ink-500">No school matches.</p>
      )}
    </>
  )
}
