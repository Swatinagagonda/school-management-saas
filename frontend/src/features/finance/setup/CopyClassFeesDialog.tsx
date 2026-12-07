import { useState } from 'react'
import { ApiError } from '@/api/client'
import { createFeeStructure } from '@/api/endpoints/finance'
import type { FeeStructureResponse, SchoolClassResponse } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { formatMoney } from '../money'
import { classesWithoutFees } from './copyTargets'

/**
 * "Copy to other classes" (owner, 2026-12-07): one class's fees, item by item, to the classes ticked. A class that
 * already has fees (for the same campus) cannot be ticked, so nothing set is overwritten. Each copy is saved the
 * same way as "Set class fees", one class at a time; a class that fails is named and the rest are kept.
 */
export function CopyClassFeesDialog({ source, classes, structures, onClose, onCopied }: {
  source: FeeStructureResponse
  classes: SchoolClassResponse[]
  structures: FeeStructureResponse[]
  onClose: () => void
  onCopied: (copied: number, failed: string[]) => void
}) {
  const free = classesWithoutFees(source, classes, structures)
  const taken = new Set(classes.filter((c) => !free.includes(c)).map((c) => c.id))
  const [ticked, setTicked] = useState<string[]>([])
  const [saving, setSaving] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)

  function toggle(id: string) {
    setTicked((current) => (current.includes(id) ? current.filter((x) => x !== id) : [...current, id]))
  }

  async function copy() {
    setSaving(true)
    setProblem(null)
    const failed: string[] = []
    let copied = 0
    for (const target of classes.filter((c) => ticked.includes(c.id))) {
      try {
        await createFeeStructure({
          name: `${target.name} fees`,
          classId: target.id,
          campusId: source.campusId ?? undefined,
          amountsYearly: source.amountsYearly === true,
          items: source.items.map((item) => ({
            feeHeadId: item.feeHeadId,
            amount: item.amount,
            frequency: item.frequency,
            dueDayOfMonth: item.dueDayOfMonth,
          })),
        })
        copied++
      } catch (err) {
        failed.push(`${target.name}${err instanceof ApiError ? ` (${err.message})` : ''}`)
      }
    }
    setSaving(false)
    if (failed.length > 0 && copied === 0) {
      setProblem(`Nothing was copied: ${failed.join(', ')}.`)
      return
    }
    onCopied(copied, failed)
  }

  return (
    <Modal
      open
      onClose={onClose}
      size="md"
      title={`Copy ${source.className}'s fees`}
      description={`${source.items.length} fees, ${formatMoney(source.monthlyTotal)} a month. Amounts can be changed afterwards with Edit.`}
      footer={
        <div className="flex justify-end gap-3">
          <Button variant="secondary" onClick={onClose} disabled={saving}>Cancel</Button>
          <Button onClick={() => void copy()} isLoading={saving} disabled={ticked.length === 0}>
            {ticked.length === 0 ? 'Copy' : `Copy to ${ticked.length} ${ticked.length === 1 ? 'class' : 'classes'}`}
          </Button>
        </div>
      }
    >
      <div className="space-y-3">
        {problem && <Alert tone="danger">{problem}</Alert>}
        {free.length === 0 ? (
          <p className="text-sm text-ink-600">
            All {classes.length} classes already have fees, so there is nothing to copy to. To change a class&apos;s
            fees, close this and press Edit on that class.
          </p>
        ) : (
          <>
            <div className="flex gap-2">
              <Button size="sm" variant="ghost" onClick={() => setTicked(free.map((c) => c.id))}>Tick all</Button>
              <Button size="sm" variant="ghost" onClick={() => setTicked([])}>Clear</Button>
            </div>
            <ul className="grid gap-1.5 sm:grid-cols-2">
              {classes.map((c) => {
                const has = taken.has(c.id)
                return (
                  <li key={c.id}>
                    <label className={`flex items-center gap-2 rounded-lg border px-3 py-2 text-sm ${has ? 'border-ink-100 text-ink-400' : 'border-ink-200 text-ink-900'}`}>
                      <input type="checkbox" disabled={has} checked={ticked.includes(c.id)} onChange={() => toggle(c.id)} />
                      {c.name}
                      {has && <span className="ml-auto text-xs">has fees</span>}
                    </label>
                  </li>
                )
              })}
            </ul>
          </>
        )}
      </div>
    </Modal>
  )
}
