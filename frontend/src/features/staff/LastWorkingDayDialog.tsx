import { useId, useState } from 'react'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { Required } from '@/features/hiring/Required'

function today(): string {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

/**
 * Leaving (owner, 2026-12-16, V85): marking someone Resigned or Terminated asks for their last working day, today filled
 * in; the experience certificate prints it. Also for someone who left before the date was kept.
 */
export function LastWorkingDayDialog({ name, label, joiningDate, current, warning, busy, error, onClose, onConfirm }: {
  name: string
  label: string
  joiningDate: string
  current?: string | null
  warning?: string
  busy: boolean
  error?: string | null
  onClose: () => void
  onConfirm: (day: string) => void
}) {
  const id = useId()
  const [day, setDay] = useState(current ?? today())
  const ok = Boolean(day) && day >= joiningDate
  return (
    <Modal open onClose={onClose} size="sm" title={`${label}: ${name}`}
      description={warning}
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button disabled={!ok} isLoading={busy} onClick={() => onConfirm(day)}>Save</Button>
        </>
      )}>
      <div className="space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        <label htmlFor={id} className="block text-sm font-medium text-ink-800">Last working day<Required />
          <input id={id} type="date" value={day} min={joiningDate} onChange={(e) => setDay(e.target.value)} className={cn(fieldStyles, 'mt-1')} />
        </label>
        <p className="text-xs text-ink-500">The experience certificate prints this date.</p>
      </div>
    </Modal>
  )
}
