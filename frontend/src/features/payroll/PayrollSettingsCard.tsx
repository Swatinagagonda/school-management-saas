import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { SlidersHorizontal } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchPayrollSettings, updatePayrollSettings } from '@/api/endpoints/payroll'
import type { DayBasis } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useSaved } from '@/lib/useSaved'
import { DAY_BASIS_LABELS } from './labels'

const BASES: DayBasis[] = ['CALENDAR_DAYS', 'WORKING_DAYS']

/**
 * How attendance turns into pay. A change applies to drafts the next time
 * the month is generated; issued slips keep the rule they were worked out with.
 */
export function PayrollSettingsCard() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const settings = useQuery({ queryKey: ['payroll', 'settings'], queryFn: fetchPayrollSettings })
  // Edits not yet saved; until there are any, the saved settings show.
  const [editBasis, setDayBasis] = useState<DayBasis | null>(null)
  const [editLates, setLates] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const dayBasis = editBasis ?? settings.data?.dayBasis ?? 'CALENDAR_DAYS'
  const lates = editLates ?? String(settings.data?.latesPerDayCut ?? 0)

  const button = useSaved()
  const save = useMutation({
    mutationFn: () => updatePayrollSettings({ dayBasis, latesPerDayCut: Number(lates) }),
    onSuccess: (next) => {
      queryClient.setQueryData(['payroll', 'settings'], next)
      setDayBasis(null)
      setLates(null)
      button.markSaved()
      toast.success('Salary settings saved. Generate the month again to apply them to drafts.')
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not save the salary settings.'),
  })

  const latesValid = /^\d{1,2}$/.test(lates) && Number(lates) <= 31

  return (
    <Card>
      <CardHeader
        title="Salary settings"
        description="How attendance turns into pay. Weekly offs, holidays and leave are always paid."
        icon={<SlidersHorizontal className="size-[18px]" aria-hidden="true" />}
      />
      <CardBody className="space-y-4">
        <fieldset>
          <legend className="mb-1.5 text-sm font-medium text-ink-700">One day&apos;s pay is basic salary divided by</legend>
          <div className="space-y-1.5">
            {BASES.map((basis) => (
              <label key={basis} className="flex items-center gap-2 text-sm text-ink-800">
                <input
                  type="radio"
                  name="day-basis"
                  value={basis}
                  checked={dayBasis === basis}
                  onChange={() => setDayBasis(basis)}
                />
                {DAY_BASIS_LABELS[basis]}
              </label>
            ))}
          </div>
        </fieldset>

        <div className="max-w-xs space-y-1">
          <label htmlFor="lates-per-day" className="block text-sm font-medium text-ink-700">
            Late arrivals that cost one day&apos;s pay
          </label>
          <input
            id="lates-per-day"
            inputMode="numeric"
            className={fieldStyles}
            value={lates}
            onChange={(e) => setLates(e.target.value.trim())}
          />
          <p className="text-xs text-ink-500">
            For example 3: every third late arrival in a month costs a day. 0 means late arrivals cost nothing.
          </p>
        </div>

        <p className="text-xs text-ink-500">
          Absent costs a day and a half day costs half a day. A working day nobody marked is paid, and shown on the
          slip so the register can be put right.
        </p>

        {error && <p role="alert" className="text-sm text-danger-700">{error}</p>}
        <Button
          onClick={() => {
            setError(null)
            save.mutate()
          }}
          isLoading={save.isPending}
          disabled={!settings.data || !latesValid}
          saved={button.saved}
        >
          Save settings
        </Button>
      </CardBody>
    </Card>
  )
}
