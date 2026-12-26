import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarClock } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchFeeStructures, fetchPlanSettings, updatePlanSettings } from '@/api/endpoints/finance'
import type { FeePlan, PlanSettings } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { SaveStatus } from '@/components/ui/SaveStatus'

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
  // Plans matter only for class fees entered as yearly amounts (owner, 2026-12-26): without any, say so and
  // show no red "choose a date" errors for settings that do nothing yet.
  const structures = useQuery({ queryKey: ['fees', 'structures'], queryFn: fetchFeeStructures })
  const inUse = (structures.data ?? []).some((s) => s.active && s.amountsYearly)
  const [draft, setDraft] = useState<PlanSettings | null>(null)
  const [problem, setProblem] = useState<string | null>(null)
  const [justSaved, setJustSaved] = useState(false)
  const save = useMutation({
    mutationFn: updatePlanSettings,
    onSuccess: () => {
      setDraft(null)
      setProblem(null)
      setJustSaved(true)
      toast.success('Payment plans saved.')
      void queryClient.invalidateQueries({ queryKey: ['fees', 'plans'] })
    },
    onError: (err) => setProblem(err instanceof ApiError ? err.message : 'Could not save the payment plans.'),
  })

  const current = draft ?? query.data
  const set = (patch: Partial<PlanSettings>) => {
    if (!current) return
    setJustSaved(false)
    setDraft({ ...current, ...patch })
  }
  function toggle(plan: FeePlan) {
    if (!current) return
    const allowed = current.allowed.includes(plan) ? current.allowed.filter((p) => p !== plan) : [...current.allowed, plan]
    set({ allowed, defaultPlan: allowed.includes(current.defaultPlan) ? current.defaultPlan : (allowed[0] ?? current.defaultPlan) })
  }

  return (
    <Card>
      <CardHeader title="Payment plans" icon={<CalendarClock className="size-[18px]" aria-hidden="true" />}
        description="How families may pay yearly class fees. Each family's plan is picked at admission." />
      <CardBody className="space-y-5">
        {query.isPending && <TableSkeleton rows={3} columns={2} />}
        {query.isError && <ErrorState message="Payment plans could not be loaded." onRetry={() => void query.refetch()} />}
        {current && (
          <>
            {problem && <Alert tone="danger">{problem}</Alert>}
            {structures.data && !inUse && (
              <Alert tone="info">
                Not in use yet: no class fees are entered as yearly amounts. Payment plans apply only to classes with
                &quot;Amounts are for the whole year&quot; ticked in Class fees.
              </Alert>
            )}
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
                  {/* Two terms needs both dates (owner, 2026-12-07): marked required, and said beside the box. */}
                  <Input label="Term 1 due on" type="date" required disabled={!canEdit} value={current.term1Due ?? ''}
                    hint="The date Term 1's half is due, e.g. 15 June"
                    error={(inUse || draft !== null) && !current.term1Due ? 'Choose the Term 1 due date' : undefined}
                    onChange={(e) => set({ term1Due: e.target.value || null })} />
                  <Input label="Term 2 due on" type="date" required disabled={!canEdit} value={current.term2Due ?? ''}
                    hint="The date Term 2's half is due, e.g. 15 November"
                    error={(inUse || draft !== null) && !current.term2Due ? 'Choose the Term 2 due date' : undefined}
                    onChange={(e) => set({ term2Due: e.target.value || null })} />
                </>
              )}
            </div>
            <p className="text-sm text-ink-600">
              Each part is an equal share of the year. A student who joins mid-year pays only for the months left.
            </p>
            {canEdit && (
              <div className="flex flex-wrap items-center gap-2">
                <Button onClick={() => save.mutate(current)} isLoading={save.isPending}
                  disabled={!draft || (current.allowed.includes('TWO_TERMS') && (!current.term1Due || !current.term2Due))}>
                  Save plans
                </Button>
                {draft && <Button variant="secondary" onClick={() => { setDraft(null); setProblem(null) }}>Cancel</Button>}
                <SaveStatus changed={draft !== null} saved={justSaved}
                  missing={current.allowed.includes('TWO_TERMS') && (!current.term1Due || !current.term2Due)
                    ? 'choose both term due dates first' : undefined} />
              </div>
            )}
          </>
        )}
      </CardBody>
    </Card>
  )
}
