import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchAiSettings, updateAiSettings } from '@/api/endpoints/ai'
import type { AiMode, AiPortal, AiSettings } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useToast } from '@/components/ui/ToastProvider'
import { useSaved } from '@/lib/useSaved'
import { SecretInput } from '@/components/ui/SecretInput'

const PORTAL_LABELS: Record<AiPortal, string> = {
  TEACHER: 'Teachers',
  PRINCIPAL: 'Principal',
  STUDENT: 'Students',
}

/**
 * Settings, AI (owner, 2026-11-28): the teacher and principal tools, the
 * student study helper (its own switch, off by default), the school's own
 * Anthropic key (never shown again, only its last 4 characters), the monthly
 * limit, and this month's use per portal. Counts only: no names, no text.
 * School admin only (ai:configure, switched by the principal); the server checks.
 */
export function AiSettingsPage() {
  return (
    <PageContainer>
      <PageHeader
        title="AI"
        description="Drafts for teachers, a daily summary for the principal and a study helper for students. A person always checks and saves."
      />
      <SettingsForm />
    </PageContainer>
  )
}

function SettingsForm() {
  const id = useId()
  const queryClient = useQueryClient()
  const toast = useToast()
  const query = useQuery({ queryKey: ['ai', 'settings'], queryFn: fetchAiSettings })
  const [enabled, setEnabled] = useState<boolean | null>(null)
  const [student, setStudent] = useState<boolean | null>(null)
  const [mode, setMode] = useState<AiMode | null>(null)
  const [limit, setLimit] = useState<string | null>(null)
  const [apiKey, setApiKey] = useState('')
  const button = useSaved()
  const reset = () => {
    setEnabled(null)
    setStudent(null)
    setMode(null)
    setLimit(null)
    setApiKey('')
  }
  const save = useMutation({
    mutationFn: ({ s, removeKey }: { s: AiSettings; removeKey?: boolean }) =>
      updateAiSettings({
        enabled: enabled ?? s.enabled,
        studentHelperOn: student ?? s.studentHelperOn,
        mode: removeKey ? 'SIMULATED' : (mode ?? (apiKey ? 'ANTHROPIC' : s.mode)),
        monthlyLimit: Number(limit ?? s.monthlyLimit),
        apiKey: apiKey || undefined,
        removeKey,
      }),
    onSuccess: (saved) => {
      queryClient.setQueryData(['ai', 'settings'], saved)
      void queryClient.invalidateQueries({ queryKey: ['ai', 'status'] })
      reset()
      button.markSaved()
      toast.success('AI settings saved.')
    },
  })

  if (query.isPending) return <Skeleton className="h-96 w-full" />
  if (query.isError) {
    return (
      <ErrorState
        message={query.error instanceof ApiError ? query.error.message : 'The settings could not be loaded.'}
        onRetry={() => void query.refetch()}
      />
    )
  }
  const s = query.data
  const limitValue = limit ?? String(s.monthlyLimit)
  const limitValid = /^\d+$/.test(limitValue) && Number(limitValue) <= 100000
  const chosenMode = mode ?? (apiKey ? 'ANTHROPIC' : s.mode)
  const canUseKey = s.keySaved || apiKey.trim() !== ''

  return (
    <form
      className="space-y-6"
      onSubmit={(e) => {
        e.preventDefault()
        if (limitValid) save.mutate({ s })
      }}
    >
      {!s.inPlan && (
        <p className="rounded-lg border border-warning-100 bg-warning-50 px-3 py-2 text-sm text-warning-700">
          AI comes with the Standard and Premium plans. Contact us to upgrade.
        </p>
      )}

      <Card>
        <CardHeader title="Who can use it" />
        <CardBody className="space-y-4">
          <label className="flex items-start gap-3 text-sm">
            <input type="checkbox" className="mt-0.5 size-4 rounded border-ink-300" checked={enabled ?? s.enabled}
              disabled={!s.inPlan} onChange={(e) => setEnabled(e.target.checked)} />
            <span>
              <span className="font-medium text-ink-900">Teachers and principal</span>
              <span className="block text-xs text-ink-500">
                Question, homework and lesson plan drafts for teachers; a daily summary for the principal. Only the
                class, subject and topic, or numbers without names, are sent.
              </span>
            </span>
          </label>
          <label className="flex items-start gap-3 text-sm">
            <input type="checkbox" className="mt-0.5 size-4 rounded border-ink-300" checked={student ?? s.studentHelperOn}
              disabled={!s.inPlan} onChange={(e) => setStudent(e.target.checked)} />
            <span>
              <span className="font-medium text-ink-900">Student study helper</span>
              <span className="block text-xs text-ink-500">
                Off unless you switch it on. It sees only the question a student types: no name, no records, and no
                chat is kept.
              </span>
            </span>
          </label>
        </CardBody>
      </Card>

      <Card>
        <CardHeader
          title="AI service"
          action={<Badge tone={s.mode === 'ANTHROPIC' ? 'success' : 'neutral'}>
            {s.mode === 'ANTHROPIC' ? 'Your key' : 'Sample answers'}
          </Badge>}
        />
        <CardBody className="space-y-4">
          <fieldset className="space-y-2 text-sm">
            <legend className="sr-only">Answers from</legend>
            <label className="flex items-start gap-3">
              <input type="radio" name={`${id}-mode`} className="mt-0.5 size-4" checked={chosenMode === 'SIMULATED'}
                onChange={() => setMode('SIMULATED')} />
              <span>
                <span className="font-medium text-ink-900">Sample answers</span>
                <span className="block text-xs text-ink-500">For trying the screens. Nothing leaves this server.</span>
              </span>
            </label>
            <label className="flex items-start gap-3">
              <input type="radio" name={`${id}-mode`} className="mt-0.5 size-4" checked={chosenMode === 'ANTHROPIC'}
                disabled={!canUseKey} onChange={() => setMode('ANTHROPIC')} />
              <span>
                <span className="font-medium text-ink-900">Anthropic Claude, with the school's own key</span>
                <span className="block text-xs text-ink-500">Anthropic does not train on what it is sent.</span>
              </span>
            </label>
          </fieldset>
          <div className="max-w-md">
            <label htmlFor={`${id}-key`} className="mb-1.5 block text-sm font-medium text-ink-700">Anthropic key</label>
            <SecretInput id={`${id}-key`} className={fieldStyles} value={apiKey} autoComplete="new-password"
              disabled={!s.keyStorageReady}
              placeholder={s.keySaved ? `Saved, ending ${s.keyLast4}` : 'Not saved'}
              onChange={(e) => setApiKey(e.target.value)} />
            <p className="mt-1 text-xs text-ink-500">
              {s.keyStorageReady
                ? 'Stored encrypted and never shown again. Leave blank to keep the saved key.'
                : 'A key can be saved once the server has PAYMENTS_ENCRYPTION_KEY set.'}
            </p>
          </div>
          {s.keySaved && (
            <Button type="button" variant="secondary" size="sm" isLoading={save.isPending}
              onClick={() => save.mutate({ s, removeKey: true })}>
              Remove the key
            </Button>
          )}
        </CardBody>
      </Card>

      <Card>
        <CardHeader title="This month" description="How many requests, from which portal. No names and no text are kept." />
        <CardBody className="space-y-4">
          <p className="text-sm text-ink-700">
            Used: <span className="font-semibold tabular-nums">{s.usedThisMonth}</span> of{' '}
            <span className="tabular-nums">{s.monthlyLimit}</span>
          </p>
          <table className="w-full max-w-md text-sm">
            <caption className="sr-only">Requests this month by portal</caption>
            <thead>
              <tr className="text-left text-xs text-ink-500">
                <th scope="col" className="py-1 font-medium">Portal</th>
                <th scope="col" className="py-1 text-right font-medium">Answered</th>
                <th scope="col" className="py-1 text-right font-medium">No answer</th>
                <th scope="col" className="py-1 text-right font-medium">Not sent</th>
              </tr>
            </thead>
            <tbody>
              {s.usage.map((u) => (
                <tr key={u.portal} className="border-t border-ink-100">
                  <th scope="row" className="py-1.5 text-left font-medium text-ink-900">{PORTAL_LABELS[u.portal]}</th>
                  <td className="py-1.5 text-right tabular-nums">{u.ok}</td>
                  <td className="py-1.5 text-right tabular-nums">{u.failed + u.refused}</td>
                  <td className="py-1.5 text-right tabular-nums">{u.blocked}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <div className="max-w-48">
            <label htmlFor={`${id}-limit`} className="mb-1.5 block text-sm font-medium text-ink-700">Requests a month</label>
            <input id={`${id}-limit`} inputMode="numeric" className={fieldStyles} value={limitValue}
              aria-invalid={!limitValid} onChange={(e) => setLimit(e.target.value.trim())} />
            {!limitValid && <p className="mt-1 text-xs text-danger-700">A whole number from 0 to 100000.</p>}
          </div>
        </CardBody>
      </Card>

      {save.isError && (
        <p role="alert" className="rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm text-danger-700">
          {save.error instanceof ApiError ? save.error.message : 'The settings could not be saved.'}
        </p>
      )}
      <div className="flex justify-end">
        <Button type="submit" isLoading={save.isPending} saved={button.saved} disabled={!limitValid}>Save</Button>
      </div>
    </form>
  )
}
