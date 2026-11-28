import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchEndingSoon, fetchPlatformPlans, fetchPlatformSettings, updatePlatformPlan, updatePlatformSettings } from '@/api/endpoints/platform'
import type { PlanFeatureCode, PlatformPlan, PlatformSettings } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useToast } from '@/components/ui/ToastProvider'
import { Link } from 'react-router-dom'
import { day, daysWords, FEATURE_LABELS, PHASE_LABELS, PHASE_TONES } from './labels'

const FEATURES: PlanFeatureCode[] = ['ONLINE_PAYMENTS', 'PARENT_PORTAL', 'AI']

/** Super Admin, Plans (2026-11-07): each plan's price, limits and features. A blank limit means no limit. */
export function PlatformPlansPage() {
  const query = useQuery({ queryKey: ['platform', 'plans'], queryFn: fetchPlatformPlans })
  return (
    <PageContainer>
      <PageHeader title="Plans" description="Prices, limits and features. A blank limit means no limit. Changes apply to every school on the plan at once." />
      {query.isPending ? <Skeleton className="h-96 w-full" /> : query.isError ? (
        <ErrorState message="The plans could not be loaded." onRetry={() => void query.refetch()} />
      ) : (
        <div className="space-y-6">{query.data.map((p) => <PlanCard key={p.code} plan={p} />)}</div>
      )}
    </PageContainer>
  )
}

const limitOk = (v: string) => v.trim() === '' || /^\d+$/.test(v.trim())
const toLimit = (v: string) => (v.trim() === '' ? null : Number(v.trim()))

function PlanCard({ plan }: { plan: PlatformPlan }) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [name, setName] = useState(plan.name)
  const [price, setPrice] = useState(String(plan.priceMinor / 100))
  const [students, setStudents] = useState(plan.maxStudents == null ? '' : String(plan.maxStudents))
  const [staff, setStaff] = useState(plan.maxStaff == null ? '' : String(plan.maxStaff))
  const [campuses, setCampuses] = useState(String(plan.maxCampuses))
  const [features, setFeatures] = useState<PlanFeatureCode[]>(plan.features)
  const ok = name.trim() !== '' && /^\d+(\.\d{1,2})?$/.test(price.trim()) && limitOk(students) && limitOk(staff) && /^\d+$/.test(campuses.trim()) && Number(campuses) >= 1
  const save = useMutation({
    mutationFn: () => updatePlatformPlan(plan.code, {
      name: name.trim(), priceMinor: Math.round(Number(price) * 100), maxStudents: toLimit(students), maxStaff: toLimit(staff),
      maxCampuses: Number(campuses), features,
    }),
    onSuccess: () => { void queryClient.invalidateQueries({ queryKey: ['platform', 'plans'] }); toast.success(`${name.trim()} saved.`) },
    onError: (e) => toast.error(e instanceof ApiError ? e.message : 'The plan could not be saved.'),
  })
  const field = (id: string, label: string, value: string, set: (v: string) => void, hint?: string) => (
    <div>
      <label htmlFor={`${plan.code}-${id}`} className="mb-1.5 block text-sm font-medium text-ink-700">{label}</label>
      <input id={`${plan.code}-${id}`} inputMode={id === 'name' ? undefined : 'decimal'} className={fieldStyles} value={value}
        placeholder={hint} onChange={(e) => set(e.target.value)} />
    </div>
  )
  return (
    <Card>
      <CardHeader title={plan.name} description={`Code ${plan.code}`} />
      <CardBody className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-3">
          {field('name', 'Name', name, setName)}
          {field('price', 'Price a month (₹)', price, setPrice)}
          {field('campuses', 'Campuses', campuses, setCampuses)}
          {field('students', 'Students', students, setStudents, 'No limit')}
          {field('staff', 'Staff', staff, setStaff, 'No limit')}
        </div>
        <fieldset>
          <legend className="mb-1.5 text-sm font-medium text-ink-700">Features</legend>
          <div className="flex flex-wrap gap-x-6 gap-y-2 text-sm">
            {FEATURES.map((f) => (
              <label key={f} className="flex items-center gap-2">
                <input type="checkbox" className="size-4 rounded border-ink-300" checked={features.includes(f)}
                  onChange={(e) => setFeatures((now) => (e.target.checked ? [...now, f] : now.filter((x) => x !== f)))} />
                {FEATURE_LABELS[f]}
              </label>
            ))}
          </div>
        </fieldset>
        <div className="flex justify-end">
          <Button disabled={!ok} isLoading={save.isPending} onClick={() => save.mutate()}>Save {plan.name}</Button>
        </div>
      </CardBody>
    </Card>
  )
}

/** Super Admin, Platform settings (2026-11-07): trial days for new schools, grace days, warning days. */
export function PlatformSettingsPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const query = useQuery({ queryKey: ['platform', 'settings'], queryFn: fetchPlatformSettings })
  const [edit, setEdit] = useState<Record<keyof PlatformSettings, string> | null>(null)
  const save = useMutation({
    mutationFn: (s: PlatformSettings) => updatePlatformSettings(s),
    onSuccess: (s) => { queryClient.setQueryData(['platform', 'settings'], s); setEdit(null); toast.success('Settings saved.') },
    onError: (e) => toast.error(e instanceof ApiError ? e.message : 'The settings could not be saved.'),
  })
  if (query.isPending) return <PageContainer><Skeleton className="h-64 w-full" /></PageContainer>
  if (query.isError) return <PageContainer><ErrorState message="The settings could not be loaded." onRetry={() => void query.refetch()} /></PageContainer>
  const v = edit ?? { defaultTrialDays: String(query.data.defaultTrialDays), graceDays: String(query.data.graceDays), warningDays: String(query.data.warningDays) }
  const ok = (Object.values(v) as string[]).every((x) => /^\d+$/.test(x.trim()))
  const rows: { key: keyof PlatformSettings; label: string; hint: string }[] = [
    { key: 'defaultTrialDays', label: 'Trial for a new school (days)', hint: 'Each school can be given more on its own page.' },
    { key: 'graceDays', label: 'Grace after a plan ends (days)', hint: 'Full use with a warning; after this the school is read-only.' },
    { key: 'warningDays', label: 'Warn before the end (days)', hint: 'The school admin sees "Your plan ends in N days"; you see Ending soon.' },
  ]
  return (
    <PageContainer>
      <PageHeader title="Platform settings" />
      <Card>
        <CardBody className="space-y-4">
          {rows.map((r) => (
            <div key={r.key} className="max-w-sm">
              <label htmlFor={`ps-${r.key}`} className="mb-1.5 block text-sm font-medium text-ink-700">{r.label}</label>
              <input id={`ps-${r.key}`} inputMode="numeric" className={fieldStyles} value={v[r.key]}
                onChange={(e) => setEdit({ ...v, [r.key]: e.target.value })} />
              <p className="mt-1 text-xs text-ink-500">{r.hint}</p>
            </div>
          ))}
          <div className="flex justify-end">
            <Button disabled={!ok || edit == null} isLoading={save.isPending}
              onClick={() => save.mutate({ defaultTrialDays: Number(v.defaultTrialDays), graceDays: Number(v.graceDays), warningDays: Number(v.warningDays) })}>
              Save
            </Button>
          </div>
        </CardBody>
      </Card>
    </PageContainer>
  )
}

/** Super Admin, Ending soon (2026-11-07): trials and paid plans ending within the warning days. */
export function PlatformEndingSoonPage() {
  const query = useQuery({ queryKey: ['platform', 'ending-soon'], queryFn: fetchEndingSoon })
  return (
    <PageContainer>
      <PageHeader title="Ending soon" description="Trials and paid plans ending within the warning days, soonest first. Test schools are left out." />
      {query.isPending ? <Skeleton className="h-64 w-full" /> : query.isError ? (
        <ErrorState message="The list could not be loaded." onRetry={() => void query.refetch()} />
      ) : query.data.length === 0 ? (
        <EmptyState title="Nothing ending soon" description="No trial or paid plan ends within the warning days." />
      ) : (
        <Card>
          <ul className="divide-y divide-ink-200">
            {query.data.map((e) => (
              <li key={e.school.id}>
                <Link to={`/platform/schools/${e.school.id}`} className="flex items-center justify-between gap-3 px-4 py-3 hover:bg-ink-50 sm:px-6">
                  <span className="min-w-0">
                    <span className="block truncate font-medium text-ink-900">{e.school.name}</span>
                    <span className="block text-xs text-ink-500">
                      <span className="font-mono">{e.school.schoolId}</span> · {e.what} on {e.school.planName} ends {day(e.endsOn)} ({daysWords(e.daysLeft)})
                    </span>
                  </span>
                  <Badge tone={PHASE_TONES[e.school.phase]}>{PHASE_LABELS[e.school.phase]}</Badge>
                </Link>
              </li>
            ))}
          </ul>
        </Card>
      )}
    </PageContainer>
  )
}
