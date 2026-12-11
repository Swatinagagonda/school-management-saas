import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { chooseStudentPlan, fetchStudentPlan } from '@/api/endpoints/finance'
import type { FeePlan } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { formatMoney } from '@/features/finance/money'
import { showMonth } from '@/lib/dates'
import { paiseToAmount, splitPaise } from '@/features/finance/setup/planSplit'
import { errorText } from '../useStudentPdfs'

const LABELS: Record<FeePlan, string> = {
  MONTHLY: 'Monthly',
  TWO_TERMS: 'Two terms',
  YEARLY: 'Yearly',
  OWN: 'Own plan (type the parts)',
}

type Row = { amount: string; dueDate: string }

/**
 * How this family pays the year (owner, 2026-12-07, steps 6 and 7): one of the school's plans, or an own plan
 * typed for them (amounts and due dates that add up exactly to the year to pay). Shown only when the class fees
 * are yearly amounts and nothing was billed yet; the first bill then follows the plan.
 */
/**
 * `onUnsavedChange`: told when a plan or parts are chosen but not yet saved, so the bill waits for them (owner,
 * 2026-12-11: "I did not choose Monthly but the bill is monthly": Own plan was ticked, never saved, and the bill
 * followed the school default).
 */
export function StudentPlanPicker({ studentId, onUnsavedChange }: { studentId: string; onUnsavedChange?: (unsaved: boolean) => void }) {
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const view = useQuery({ queryKey: ['students', studentId, 'plan'], queryFn: () => fetchStudentPlan(studentId), retry: false })
  const [plan, setPlan] = useState<FeePlan | null>(null)
  // Null until the parts are typed in: until then, the saved own plan's parts, or two empty ones (owner, 2026-12-11:
  // back on this step, the parts typed before show again).
  const [edited, setEdited] = useState<Row[] | null>(null)
  function setRows(next: Row[]) {
    setEdited(next)
    onUnsavedChange?.(true)
  }
  const saved = view.data?.plan === 'OWN' && view.data.parts.length > 0
    ? view.data.parts.map((p) => ({ amount: p.amount, dueDate: p.dueDate }))
    : null
  const rows: Row[] = edited ?? saved ?? [{ amount: '', dueDate: '' }, { amount: '', dueDate: '' }]
  const [problem, setProblem] = useState<string | null>(null)
  const save = useMutation({
    mutationFn: (p: FeePlan) => chooseStudentPlan(studentId, p, p === 'OWN' ? rows.map((r) => ({ amount: r.amount.trim(), dueDate: r.dueDate })) : undefined),
    onSuccess: () => {
      setProblem(null)
      setPlan(null)
      setEdited(null)
      onUnsavedChange?.(false)
      void queryClient.invalidateQueries({ queryKey: ['students', studentId] })
    },
    onError: (err) => setProblem(errorText(err, 'Could not save the plan.')),
  })

  const v = view.data
  // The server leaves out an empty field (non_null), so "no year to pay" is a missing field, not null (2026-12-11).
  if (!v || v.yearToPay === null || v.yearToPay === undefined || v.settled) return null
  const chosen = plan ?? v.plan
  const options: FeePlan[] = [...v.allowed.filter((p) => p !== 'OWN'), 'OWN']
  const year = v.yearToPay
  const typedPaise = rows.reduce((sum, r) => sum + (/^\d+(\.\d{1,2})?$/.test(r.amount.trim()) ? splitPaise(r.amount.trim(), 1)[0]! : 0), 0)
  const yearPaise = splitPaise(year, 1)[0]!
  const left = yearPaise - typedPaise

  return (
    <Card>
      <CardHeader title="How the family pays" description={`The year to pay is ${formatMoney(year)}.`} />
      <CardBody className="space-y-4">
        {problem && <Alert tone="danger">{problem}</Alert>}
        {/* How the year to pay is made up (owner, 2026-12-11: "I set ₹25,000, why ₹8,333?"). */}
        {v.year && (
          <dl className="space-y-1 rounded-lg bg-ink-50 px-3 py-2.5 text-sm" aria-label="How the year to pay is made up">
            <div className="flex justify-between gap-3"><dt className="text-ink-600">Fees for the whole year</dt><dd className="font-medium text-ink-900">{formatMoney(v.year.yearFees)}</dd></div>
            {v.year.monthsLeft < v.year.monthsInYear && (
              <div className="flex justify-between gap-3">
                <dt className="text-ink-600">
                  Joined in {showMonth(v.year.from)}: {v.year.monthsLeft} of {v.year.monthsInYear} months left ({showMonth(v.year.from)} to {showMonth(v.year.to)})
                </dt>
                <dd className="font-medium text-ink-900">{formatMoney(v.year.monthsAmount)}</dd>
              </div>
            )}
            {Number(v.year.discount) > 0 && (
              <div className="flex justify-between gap-3"><dt className="text-ink-600">Discount</dt><dd className="font-medium text-ink-900">−{formatMoney(v.year.discount)}</dd></div>
            )}
            <div className="flex justify-between gap-3 border-t border-ink-200 pt-1"><dt className="font-medium text-ink-900">To pay this year</dt><dd className="font-semibold text-ink-900">{formatMoney(year)}</dd></div>
          </dl>
        )}
        {/* One feature in two places (owner, 2026-12-11): the school's plans come from Fee setup. */}
        <p className="flex flex-wrap items-center justify-between gap-2 text-sm text-ink-600">
          <span>The plans your school offers, set in Fee setup. Choose one for this family.</span>
          {can('fee:manage') && (
            <Link to="/fees/setup?tab=plans" className="font-medium text-brand-700 hover:underline">Change in Fee setup</Link>
          )}
        </p>
        <div role="radiogroup" aria-label="Payment plan" className="grid gap-2 sm:grid-cols-2">
          {options.map((p) => (
            <label key={p} className={`flex items-center gap-2 rounded-lg border px-3 py-2 text-sm ${chosen === p ? 'border-brand-500 bg-brand-50' : 'border-ink-200'}`}>
              <input type="radio" name="plan" checked={chosen === p} onChange={() => {
                setPlan(p)
                onUnsavedChange?.(p !== v.plan || edited !== null)
              }} />
              {LABELS[p]}{!v.chosen && v.plan === p && <span className="text-xs text-ink-500">(school default)</span>}
            </label>
          ))}
        </div>

        {chosen === 'OWN' && (
          <div className="space-y-2">
            <p className="text-sm text-ink-700">
              Type how much the family pays in each part and when. The parts must add up to <span className="font-semibold">{formatMoney(year)}</span>.
            </p>
            {rows.map((row, i) => (
              <div key={i} className="flex flex-wrap items-end gap-2">
                <label className="block text-sm font-medium text-ink-700">
                  Part {i + 1} amount
                  <input className={`${fieldStyles} mt-1`} inputMode="decimal" value={row.amount}
                    onChange={(e) => setRows(rows.map((r, j) => (j === i ? { ...r, amount: e.target.value } : r)))} />
                </label>
                <label className="block text-sm font-medium text-ink-700">
                  Part {i + 1} due on
                  <input type="date" className={`${fieldStyles} mt-1`} value={row.dueDate}
                    onChange={(e) => setRows(rows.map((r, j) => (j === i ? { ...r, dueDate: e.target.value } : r)))} />
                </label>
                {rows.length > 1 && (
                  <Button size="sm" variant="ghost" aria-label={`Remove part ${i + 1}`} onClick={() => setRows(rows.filter((_, j) => j !== i))}
                    leftIcon={<Trash2 className="size-4" aria-hidden="true" />}>Remove</Button>
                )}
              </div>
            ))}
            <div className="flex flex-wrap items-center gap-3">
              {rows.length < 12 && (
                <Button size="sm" variant="secondary" onClick={() => setRows([...rows, { amount: '', dueDate: '' }])}
                  leftIcon={<Plus className="size-4" aria-hidden="true" />}>Add a part</Button>
              )}
              <Button size="sm" variant="ghost" onClick={() => {
                // Equal parts of the year, the leftover paise in the last.
                const each = splitPaise(year, rows.length)
                setRows(rows.map((r, j) => ({ ...r, amount: paiseToAmount(each[j]!) })))
              }}>Split equally</Button>
              <span className={`text-sm ${left === 0 ? 'text-success-700' : 'text-warning-700'}`}>
                Typed so far {formatMoney(paiseToAmount(typedPaise))} of {formatMoney(year)}
                {' · '}
                {left === 0 ? '✓ Adds up' : `${formatMoney(paiseToAmount(Math.abs(left)))} ${left > 0 ? 'still to add' : 'too much'}`}
              </span>
            </div>
            {left === 0 && rows.some((r) => !r.dueDate) && (
              <p className="text-sm text-warning-700">Pick a due date for each part.</p>
            )}
          </div>
        )}

        <Button onClick={() => save.mutate(chosen)} isLoading={save.isPending}
          disabled={chosen === 'OWN' && (left !== 0 || rows.some((r) => !r.dueDate))}>
          {v.chosen && plan === null ? 'Plan saved' : `Use ${LABELS[chosen].replace(' (type the parts)', '')}`}
        </Button>
      </CardBody>
    </Card>
  )
}
