import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Clock, Plus, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import {
  createPeriodSlot,
  deletePeriodSlot,
  fetchPeriodSlots,
} from '@/api/endpoints/timetable'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { Modal } from '@/components/ui/Modal'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'

/** "08:00:00" -> "08:00". */
function time(value: string): string {
  return value.slice(0, 5)
}

/**
 * The bell schedule (TTB-1).
 *
 * Breaks are slots like any other, which is what lets a grid show "Break"
 * rather than an empty cell that looks like an unscheduled period.
 */
export function PeriodSlotsPage() {
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canManage = can('timetable:manage')

  const [showForm, setShowForm] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const [periodNumber, setPeriodNumber] = useState('1')
  const [label, setLabel] = useState('')
  const [startTime, setStartTime] = useState('08:00')
  const [endTime, setEndTime] = useState('08:40')
  const [breakSlot, setBreakSlot] = useState(false)

  const slotsQuery = useQuery({
    queryKey: ['timetable', 'period-slots'],
    queryFn: fetchPeriodSlots,
  })

  const invalidate = () => void queryClient.invalidateQueries({ queryKey: ['timetable'] })

  const save = useMutation({
    mutationFn: () =>
      createPeriodSlot({
        periodNumber: Number(periodNumber),
        label: label || null,
        startTime,
        endTime,
        breakSlot,
        campusId: null,
      }),
    onSuccess: () => {
      invalidate()
      setShowForm(false)
      setLabel('')
      // Nudge the next period number along, which is how a schedule is
      // actually entered: one period after another.
      setPeriodNumber(String(Number(periodNumber) + 1))
      setStartTime(endTime)
    },
  })

  const remove = useMutation({ mutationFn: deletePeriodSlot, onSuccess: invalidate })

  async function run(action: () => Promise<unknown>, fallback: string) {
    setError(null)
    try {
      await action()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : fallback)
    }
  }

  const slots = slotsQuery.data ?? []

  return (
    <PageContainer>
      <PageHeader
        title="Period timings"
        description="When each period starts and ends; every timetable is built from these. Breaks are numbered too, so Period 1, Period 2, Break, Period 4."
        action={
          canManage ? (
            <Button
              onClick={() => setShowForm(true)}
              leftIcon={<Plus className="size-4" aria-hidden="true" />}
            >
              Add period
            </Button>
          ) : undefined
        }
      />

      {error && !showForm && (
        <div
          className="mb-4 rounded-lg border border-danger-100 bg-danger-50 px-4 py-3 text-sm text-danger-700"
          role="alert"
        >
          {error}
        </div>
      )}

      {showForm && canManage && (
        <Modal
          open
          onClose={() => setShowForm(false)}
          title="Add a period"
          description="Times may touch but not overlap."
          footer={
            <>
              <Button variant="secondary" onClick={() => setShowForm(false)}>
                Cancel
              </Button>
              <Button
                isLoading={save.isPending}
                onClick={() => void run(() => save.mutateAsync(), 'Could not add the period')}
              >
                Add period
              </Button>
            </>
          }
        >
          <div className="space-y-4">
            {error && (
              <div className="rounded-lg border border-danger-100 bg-danger-50 px-4 py-3 text-sm text-danger-700" role="alert">
                {error}
              </div>
            )}
            <div className="grid gap-4 sm:grid-cols-2">
              <Input
                label="Period number"
                type="number"
                min={1}
                max={20}
                value={periodNumber}
                onChange={(event) => setPeriodNumber(event.target.value)}
              />
              <Input
                label="Label"
                value={label}
                onChange={(event) => setLabel(event.target.value)}
                maxLength={40}
                hint='Optional, such as "Lunch". Blank reads as "Period 3".'
              />
              <Input
                label="Starts"
                type="time"
                value={startTime}
                onChange={(event) => setStartTime(event.target.value)}
              />
              <Input
                label="Ends"
                type="time"
                value={endTime}
                onChange={(event) => setEndTime(event.target.value)}
              />
            </div>

            <label className="flex items-center gap-2 text-sm text-ink-700">
              <input
                type="checkbox"
                checked={breakSlot}
                onChange={(event) => setBreakSlot(event.target.checked)}
                className="size-4 rounded border-ink-300"
              />
              This is a break, not a teaching period
            </label>
          </div>
        </Modal>
      )}

      <Card>
        <CardBody className="p-0">
          {slotsQuery.isPending && <TableSkeleton rows={4} columns={3} />}

          {slotsQuery.isError && (
            <ErrorState
              message="The period timings could not be loaded."
              onRetry={() => void slotsQuery.refetch()}
            />
          )}

          {slotsQuery.isSuccess && slots.length === 0 && (
            <EmptyState
              title="No periods yet"
              description="Add the school's periods before building a timetable."
              icon={<Clock className="size-6" aria-hidden="true" />}
              action={
                canManage ? (
                  <Button onClick={() => setShowForm(true)}>Add period</Button>
                ) : undefined
              }
            />
          )}

          {slotsQuery.isSuccess && slots.length > 0 && (
            <ul className="divide-y divide-ink-200">
              {slots.map((slot) => (
                <li
                  key={slot.id}
                  className="flex flex-col gap-2 px-5 py-3.5 sm:flex-row sm:items-center sm:justify-between"
                >
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="text-sm font-medium text-ink-900">
                        {slot.displayName}
                      </span>
                      {slot.breakSlot && <Badge tone="warning">Break</Badge>}
                      {slot.inUse && <Badge tone="info">in the timetable</Badge>}
                    </div>
                    <p className="mt-0.5 text-sm text-ink-500">
                      {time(slot.startTime)} &ndash; {time(slot.endTime)}
                      {slot.campusName && ` · ${slot.campusName}`}
                    </p>
                  </div>

                  {canManage && (
                    <Button
                      size="sm"
                      variant="dangerGhost"
                      onClick={() =>
                        void run(
                          () => remove.mutateAsync(slot.id),
                          'Could not remove the period',
                        )
                      }
                      leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                    >
                      Remove
                    </Button>
                  )}
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}
