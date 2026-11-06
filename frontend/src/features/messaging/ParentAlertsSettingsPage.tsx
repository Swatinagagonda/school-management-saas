import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { useId, useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchHomeworkAlertSettings, saveHomeworkAlertSettings } from '@/api/endpoints/homework'
import { fetchMessagingSettings, fetchMessagingSummary, updateMessagingSettings } from '@/api/endpoints/messaging'
import type { AlertRoute, HomeworkAlertSettings, MessagingSettings } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useToast } from '@/components/ui/ToastProvider'
import { useSaved } from '@/lib/useSaved'
import { ROUTE_LABELS } from './labels'

/** "21:00:00" from the server, "21:00" for a time field. */
const hhmm = (time: string) => time.slice(0, 5)

/**
 * Settings, Parent alerts: which SMS and WhatsApp alerts go to the primary
 * guardian, by which channel, when fee reminders go, quiet hours and the
 * daily limit. School admins only (messaging:manage); the server checks.
 */
export function ParentAlertsSettingsPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const id = useId()
  const query = useQuery({ queryKey: ['messaging', 'settings'], queryFn: fetchMessagingSettings })
  const summary = useQuery({ queryKey: ['messaging', 'summary'], queryFn: fetchMessagingSummary })
  // Edits, over what is stored; null until something changes.
  const [draft, setDraft] = useState<MessagingSettings | null>(null)
  const form = draft ?? query.data
  const change = (patch: Partial<MessagingSettings>) => setDraft({ ...form!, ...patch })

  const button = useSaved()
  const save = useMutation({
    mutationFn: () => updateMessagingSettings({ ...form!, quietFrom: hhmm(form!.quietFrom), quietUntil: hhmm(form!.quietUntil) }),
    onSuccess: (saved) => {
      queryClient.setQueryData(['messaging', 'settings'], saved)
      void queryClient.invalidateQueries({ queryKey: ['messaging', 'summary'] })
      setDraft(null)
      button.markSaved()
      toast.success('Parent alert settings saved.')
    },
  })

  return (
    <PageContainer>
      <PageHeader
        title="Parent alerts"
        description="SMS and WhatsApp messages to each student's primary guardian: absences, fee reminders and results."
        action={
          <Link to="/messages" className="text-sm font-medium text-brand-700 hover:text-brand-800">
            Message log
          </Link>
        }
      />

      {summary.data && (
        <Card className="mb-6">
          <CardBody className="flex flex-wrap items-center gap-3 text-sm">
            {summary.data.testMode ? (
              <Badge tone="info">Test mode</Badge>
            ) : (
              <Badge tone="success">Sending</Badge>
            )}
            <p className="min-w-0 flex-1 text-ink-600">
              {summary.data.testMode
                ? 'Messages are written and kept in the log, and nothing is sent to any phone. The provider is chosen on the server.'
                : `SMS by ${summary.data.smsProvider}, WhatsApp by ${summary.data.whatsAppProvider}.`}
            </p>
            <p className="text-ink-600">
              Today: <span className="font-medium text-ink-900">{summary.data.handedToday}</span> of {summary.data.dailyCap}
            </p>
          </CardBody>
        </Card>
      )}

      {query.isPending && <Skeleton className="h-96 w-full" />}
      {query.isError && (
        <ErrorState
          message={query.error instanceof ApiError ? query.error.message : 'The settings could not be loaded.'}
          onRetry={() => void query.refetch()}
        />
      )}

      {form && (
        <form
          className="space-y-6"
          onSubmit={(e) => {
            e.preventDefault()
            save.mutate()
          }}
        >
          <Card>
            <CardHeader title="Alerts" description="Each goes to the primary guardian only. WhatsApp needs the parent's agreement, recorded on the student's profile." />
            <CardBody className="space-y-4">
              <AlertRow
                id={`${id}-absence`}
                label="Absence"
                hint="When a child is marked absent. Also needs “Tell guardians about absences” in the attendance settings."
                enabled={form.absenceEnabled}
                route={form.absenceRoute}
                onEnabled={(v) => change({ absenceEnabled: v })}
                onRoute={(v) => change({ absenceRoute: v })}
              />
              <AlertRow
                id={`${id}-fees`}
                label="Fee reminders"
                hint="Before the due date and after it, while unpaid."
                enabled={form.feeRemindersEnabled}
                route={form.feeRoute}
                onEnabled={(v) => change({ feeRemindersEnabled: v })}
                onRoute={(v) => change({ feeRoute: v })}
              />
              <AlertRow
                id={`${id}-results`}
                label="Results published"
                hint="When an exam's results are published. No marks are in the message."
                enabled={form.resultsEnabled}
                route={form.resultsRoute}
                onEnabled={(v) => change({ resultsEnabled: v })}
                onRoute={(v) => change({ resultsRoute: v })}
              />
              <label className="flex items-start gap-3 text-sm">
                <input type="checkbox" className="mt-0.5 size-4 rounded border-ink-300" checked={form.paymentReceiptsEnabled}
                  onChange={(e) => change({ paymentReceiptsEnabled: e.target.checked })} />
                <span>
                  <span className="font-medium text-ink-900">Payment received</span>
                  <span className="block text-xs text-ink-500">
                    After a fee is paid online: the amount and the receipt number. By the fee reminders' channel.
                  </span>
                </span>
              </label>
            </CardBody>
          </Card>

          <Card>
            <CardHeader title="Fee reminders" description="Never for a paid fee bill." />
            <CardBody className="grid gap-4 sm:grid-cols-3">
              <NumberField
                id={`${id}-before`}
                label="Days before the due date"
                value={form.reminderDaysBefore}
                min={0}
                max={30}
                onChange={(v) => change({ reminderDaysBefore: v })}
              />
              <NumberField
                id={`${id}-repeat`}
                label="Then, after the due date, every (days)"
                value={form.overdueRepeatDays}
                min={1}
                max={60}
                onChange={(v) => change({ overdueRepeatDays: v })}
              />
              <NumberField
                id={`${id}-max`}
                label="At most, after the due date"
                value={form.overdueMax}
                min={0}
                max={10}
                onChange={(v) => change({ overdueMax: v })}
              />
              <label className="flex items-start gap-3 text-sm sm:col-span-3">
                <input
                  type="checkbox"
                  className="mt-0.5 size-4 rounded border-ink-300"
                  checked={form.remindLateFeeExempt}
                  onChange={(e) => change({ remindLateFeeExempt: e.target.checked })}
                />
                <span>
                  <span className="font-medium text-ink-900">Send overdue reminders to students exempt from late fees</span>
                  <span className="block text-xs text-ink-500">
                    Off: a student with an active late-fee exemption gets the reminder before the due date only.
                  </span>
                </span>
              </label>
            </CardBody>
          </Card>

          <Card>
            <CardHeader title="Quiet hours and daily limit" />
            <CardBody className="grid gap-4 sm:grid-cols-3">
              <div>
                <label htmlFor={`${id}-quiet-from`} className="mb-1.5 block text-sm font-medium text-ink-700">No messages from</label>
                <input id={`${id}-quiet-from`} type="time" className={fieldStyles} value={hhmm(form.quietFrom)}
                  onChange={(e) => change({ quietFrom: e.target.value })} required />
              </div>
              <div>
                <label htmlFor={`${id}-quiet-until`} className="mb-1.5 block text-sm font-medium text-ink-700">Until</label>
                <input id={`${id}-quiet-until`} type="time" className={fieldStyles} value={hhmm(form.quietUntil)}
                  onChange={(e) => change({ quietUntil: e.target.value })} required />
              </div>
              <NumberField
                id={`${id}-cap`}
                label="At most, messages a day"
                value={form.dailyCap}
                min={0}
                max={100000}
                onChange={(v) => change({ dailyCap: v })}
              />
              <p className="text-xs text-ink-500 sm:col-span-3">
                A message raised in quiet hours waits until they end. Past the daily limit, messages are not sent and
                administrators are told; they can be sent again from the message log.
              </p>
            </CardBody>
          </Card>

          {save.isError && (
            <p role="alert" className="rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm text-danger-700">
              {save.error instanceof ApiError ? save.error.message : 'The settings could not be saved.'}
            </p>
          )}
          <div className="flex justify-end gap-3">
            <Button variant="secondary" type="button" disabled={!draft} onClick={() => setDraft(null)}>
              Undo changes
            </Button>
            <Button type="submit" isLoading={save.isPending} disabled={!draft} saved={button.saved}>
              Save
            </Button>
          </div>
        </form>
      )}
      <HomeworkAlertCard />
    </PageContainer>
  )
}

/**
 * The evening homework message (owner, 2026-11-06): on or off, its channel, and the time. It lists the
 * subjects with homework due on the next school day, so on a Friday it covers Monday. Saved on its own.
 */
function HomeworkAlertCard() {
  const queryClient = useQueryClient()
  const id = useId()
  const query = useQuery({ queryKey: ['messaging', 'settings', 'homework'], queryFn: fetchHomeworkAlertSettings })
  const [draft, setDraft] = useState<HomeworkAlertSettings | null>(null)
  const button = useSaved()
  const save = useMutation({
    mutationFn: saveHomeworkAlertSettings,
    onSuccess: (saved) => {
      queryClient.setQueryData(['messaging', 'settings', 'homework'], saved)
      setDraft(null)
      button.markSaved()
    },
  })
  if (!query.data) return null
  const form = draft ?? query.data
  const change = (next: Partial<HomeworkAlertSettings>) => setDraft({ ...form, ...next })

  return (
    <Card className="mt-6">
      <CardHeader
        title="Homework"
        description="One message each evening listing the subjects with homework due on the next school day. Teachers can also send urgent homework at once."
      />
      <CardBody className="space-y-4">
        <AlertRow
          id={`${id}-homework`}
          label="Evening homework message"
          hint="Days off and holidays are skipped: on a Friday it covers Monday."
          enabled={form.enabled}
          route={form.route}
          onEnabled={(enabled) => change({ enabled })}
          onRoute={(route) => change({ route })}
        />
        <div className="w-40">
          <label htmlFor={`${id}-homework-time`} className="mb-1.5 block text-sm font-medium text-ink-700">Send at</label>
          <input id={`${id}-homework-time`} type="time" className={fieldStyles} value={hhmm(form.sendAt)} disabled={!form.enabled}
            required onChange={(e) => change({ sendAt: e.target.value })} />
        </div>
        {save.isError && (
          <p role="alert" className="rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm text-danger-700">
            {save.error instanceof ApiError ? save.error.message : 'The homework message could not be saved.'}
          </p>
        )}
        <div className="flex justify-end gap-3">
          <Button variant="secondary" type="button" disabled={!draft} onClick={() => setDraft(null)}>
            Undo changes
          </Button>
          <Button type="button" isLoading={save.isPending} disabled={!draft} saved={button.saved}
            onClick={() => save.mutate({ ...form, sendAt: hhmm(form.sendAt) })}>
            Save
          </Button>
        </div>
      </CardBody>
    </Card>
  )
}

function AlertRow({
  id,
  label,
  hint,
  enabled,
  route,
  onEnabled,
  onRoute,
}: {
  id: string
  label: string
  hint: string
  enabled: boolean
  route: AlertRoute
  onEnabled: (value: boolean) => void
  onRoute: (value: AlertRoute) => void
}) {
  return (
    <div className="flex flex-wrap items-start gap-3">
      <label className="flex min-w-0 flex-1 items-start gap-3 text-sm">
        <input type="checkbox" className="mt-0.5 size-4 rounded border-ink-300" checked={enabled}
          onChange={(e) => onEnabled(e.target.checked)} />
        <span>
          <span className="font-medium text-ink-900">{label}</span>
          <span className="block text-xs text-ink-500">{hint}</span>
        </span>
      </label>
      <div className="w-full sm:w-52">
        <label htmlFor={id} className="sr-only">{`${label}: channel`}</label>
        <select id={id} className={fieldStyles} value={route} disabled={!enabled}
          onChange={(e) => onRoute(e.target.value as AlertRoute)}>
          {(Object.keys(ROUTE_LABELS) as AlertRoute[]).map((r) => (
            <option key={r} value={r}>{ROUTE_LABELS[r]}</option>
          ))}
        </select>
      </div>
    </div>
  )
}

function NumberField({ id, label, value, min, max, onChange }: {
  id: string
  label: string
  value: number
  min: number
  max: number
  onChange: (value: number) => void
}) {
  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-sm font-medium text-ink-700">{label}</label>
      <input id={id} type="number" inputMode="numeric" className={fieldStyles} value={value} min={min} max={max}
        required onChange={(e) => onChange(Number(e.target.value))} />
    </div>
  )
}
