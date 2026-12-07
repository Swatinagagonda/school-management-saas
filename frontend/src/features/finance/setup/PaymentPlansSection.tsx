import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarClock } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchPlanSettings, updatePlanSettings } from '@/api/endpoints/finance'
import type { FeePlan, PlanSettings } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'

const PLAN_LABELS: Record<Exclude<FeePlan, 'OWN'>, { label: string; hint: string }> = {
  MONTHLY: { label: 'Monthly', hint: 'The year in equal parts, one a month' },
  TWO_TERMS: { label: 'Two terms', hint: 'Half on each term date' },
  YEARLY: { label: 'Yearly', hint: 'The whole year at once' },
}
const PLANS = Object.keys(PLAN_LABELS) as Exclude<FeePlan, 'OWN'>[]

/**
 * Payment plans (owner, 2026-12-07): how a class fee list of yearly amounts is paid. The school allows Monthly,
 * Two terms and Yearly, picks the default, and sets the billing months and the two term dates. Lists of per-charge
 * amounts are not affected.
 */
export function PaymentPlansSection() {
  const { can } = useAuth()
  const canEdit = can('fee:manage')
  const toast = useToast()
  const queryClient = useQueryClient()
  const query = useQuery({ queryKey: ['fees', 'plans', 'settings'], queryFn: fetchPlanSettings })
  const [draft, setDraft] = useState<PlanSettings | null>(null)
  const [problem, setProblem] = useState<string | null>(null)
  const save = useMutation({
    mutationFn: updatePlanSettings,
    onSuccess: () => {
      setDraft(null)
      setProblem(null)
      toast.success('Payment plans saved.')
      void queryClient.invalidateQueries({ queryKey: ['fees', 'plans'] })
    },
    onError: (err) => setProblem(err instanceof ApiError ? err.message : 'Could not save the payment plans.'),
  })

  const current = draft ?? query.data
  const set = (patch: Partial<PlanSettings>) => current && setDraft({ ...current, ...patch })
  function toggle(plan: FeePlan) {
    if (!current) return
    const allowed = current.allowed.includes(plan) ? current.allowed.filter((p) => p !== plan) : [...current.allowed, plan]
    set({ allowed, defaultPlan: allowed.includes(current.defaultPlan) ? current.defaultPlan : (allowed[0] ?? current.defaultPlan) })
  }

  return (
    <Card>
      <CardHeader title="Payment plans" icon={<CalendarClock className="size-[18px]" aria-hidden="true" />}
        description="For class fees entered as yearly amounts: how families may pay the year. Other class fees are not affected." />
      <CardBody className="space-y-5">
        {query.isPending && <TableSkeleton rows={3} columns={2} />}
        {query.isError && <ErrorState message="Payment plans could not be loaded." onRetry={() => void query.refetch()} />}
        {current && (
          <>
            {problem && <Alert tone="danger">{problem}</Alert>}
            <fieldset>
              <legend className="mb-2 text-sm font-medium text-ink-700">Plans families may choose</legend>
              <div className="grid gap-2 sm:grid-cols-3">
                {PLANS.map((p) => (
                  <label key={p} className="flex items-start gap-2 rounded-lg border border-ink-200 px-3 py-2 text-sm">
                    <input type="checkbox" className="mt-0.5" disabled={!canEdit} checked={current.allowed.includes(p)} onChange={() => toggle(p)} />
                    <span>
                      <span className="block font-medium text-ink-900">{PLAN_LABELS[p].label}</span>
                      <span className="block text-xs text-ink-500">{PLAN_LABELS[p].hint}</span>
                    </span>
                  </label>
                ))}
              </div>
            </fieldset>
            <div className="grid gap-4 sm:grid-cols-2">
              <div>
                <label htmlFor="default-plan" className="mb-1.5 block text-sm font-medium text-ink-700">Default plan</label>
                <select id="default-plan" className={fieldStyles} disabled={!canEdit} value={current.defaultPlan}
                  onChange={(e) => set({ defaultPlan: e.target.value as FeePlan })}>
                  {current.allowed.filter((p) => p !== 'OWN').map((p) => (
                    <option key={p} value={p}>{PLAN_LABELS[p as Exclude<FeePlan, 'OWN'>].label}</option>
                  ))}
                </select>
              </div>
              <Input label="Billing months (Monthly)" inputMode="numeric" disabled={!canEdit}
                hint="From the school year's first month, e.g. 10 for April to January"
                value={String(current.billingMonths)} onChange={(e) => set({ billingMonths: Number(e.target.value) || 0 })} />
              {current.allowed.includes('TWO_TERMS') && (
                <>
                  <Input label="Term 1 due on" type="date" disabled={!canEdit} value={current.term1Due ?? ''}
                    onChange={(e) => set({ term1Due: e.target.value || null })} />
                  <Input label="Term 2 due on" type="date" disabled={!canEdit} value={current.term2Due ?? ''}
                    onChange={(e) => set({ term2Due: e.target.value || null })} />
                </>
              )}
            </div>
            <p className="text-sm text-ink-600">
              Each part is the year divided equally, rounded down to the paisa; the last part takes the few paise left,
              so the parts always add up to the year. A student who joins mid-year pays only for the months left.
            </p>
            {canEdit && (
              <div className="flex gap-2">
                <Button onClick={() => save.mutate(current)} isLoading={save.isPending} disabled={!draft}>Save plans</Button>
                {draft && <Button variant="secondary" onClick={() => { setDraft(null); setProblem(null) }}>Cancel</Button>}
              </div>
            )}
          </>
        )}
      </CardBody>
    </Card>
  )
}
