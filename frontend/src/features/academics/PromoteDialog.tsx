import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchClasses, promoteStudents } from '@/api/endpoints/academics'
import { fetchSessions } from '@/api/endpoints/schoolAdmin'
import type { EnrollmentResponse, PromotionResult, SectionResponse } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'

interface PromoteDialogProps {
  open: boolean
  onClose: () => void
  section: SectionResponse
  roster: EnrollmentResponse[]
}

/**
 * Promote a section into next year's class.
 *
 * Everyone starts ticked; untick a student who is being held back. This
 * year's register is not changed -- the school keeps working in the current
 * session until it switches -- so promoting early in March is safe.
 */
export function PromoteDialog({ open, onClose, section, roster }: PromoteDialogProps) {
  const queryClient = useQueryClient()
  const sessions = useQuery({ queryKey: ['settings', 'sessions'], queryFn: fetchSessions, enabled: open })
  const classes = useQuery({ queryKey: ['academics', 'classes'], queryFn: fetchClasses, enabled: open })

  const current = sessions.data?.find((s) => s.current)
  const later = (sessions.data ?? []).filter((s) => current && s.startDate > current.startDate)
  const thisClass = classes.data?.find((c) => c.id === section.classId)
  // The next class up is the usual target; the clerk can pick any.
  const nextClass = (classes.data ?? [])
    .filter((c) => thisClass && c.numericLevel > thisClass.numericLevel)
    .sort((a, b) => a.numericLevel - b.numericLevel)[0]

  const [sessionId, setSessionId] = useState('')
  const [classId, setClassId] = useState('')
  const [sectionId, setSectionId] = useState('')
  const [unticked, setUnticked] = useState<Set<string>>(new Set())
  const [error, setError] = useState<string | null>(null)
  const [result, setResult] = useState<PromotionResult | null>(null)

  const targetSessionId = sessionId || later[0]?.id || ''
  const targetClassId = classId || nextClass?.id || ''
  const targetClass = classes.data?.find((c) => c.id === targetClassId)
  const targetSectionId =
    sectionId || targetClass?.sections.find((s) => s.name === section.name)?.id || targetClass?.sections[0]?.id || ''
  const chosen = roster.filter((e) => !unticked.has(e.studentId))

  const promote = useMutation({
    mutationFn: () =>
      promoteStudents({
        fromSectionId: section.id,
        toSessionId: targetSessionId,
        toSectionId: targetSectionId,
        studentIds: chosen.map((e) => e.studentId),
      }),
    onSuccess: (r) => {
      setResult(r)
      void queryClient.invalidateQueries({ queryKey: ['academics'] })
    },
  })

  async function onPromote() {
    setError(null)
    try {
      await promote.mutateAsync()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not promote these students.')
    }
  }

  function close() {
    setResult(null)
    setError(null)
    setUnticked(new Set())
    onClose()
  }

  const noLaterSession = sessions.isSuccess && later.length === 0

  return (
    <Modal
      open={open}
      onClose={close}
      size="md"
      title={`Promote ${section.displayName}`}
      description="Places the ticked students in next session's class. This session's register is not changed."
      footer={
        result ? (
          <Button onClick={close}>Done</Button>
        ) : (
          <>
            <Button variant="secondary" onClick={close}>Cancel</Button>
            <Button
              isLoading={promote.isPending}
              disabled={noLaterSession || !targetSessionId || !targetSectionId || chosen.length === 0}
              onClick={() => void onPromote()}
            >
              Promote {chosen.length} student{chosen.length === 1 ? '' : 's'}
            </Button>
          </>
        )
      }
    >
      {result ? (
        <div className="space-y-3">
          <Alert tone="success" title={`${result.promoted} promoted to ${result.toSectionName}, ${result.toSessionName}`} />
          {result.skipped.length > 0 && (
            <div>
              <p className="mb-1 text-sm font-medium text-ink-800">Not promoted</p>
              <ul className="space-y-1 text-sm text-ink-600">
                {result.skipped.map((s) => (
                  <li key={s.studentId}>
                    {s.studentName ?? 'A student'}: {s.reason}
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      ) : (
        <div className="space-y-4">
          {error && <Alert tone="danger">{error}</Alert>}
          {noLaterSession && (
            <Alert tone="warning">
              There is no session after {current?.name}. Create next year's session under Academic sessions first.
            </Alert>
          )}

          <div className="grid gap-3 sm:grid-cols-3">
            <div>
              <label htmlFor="promote-session" className="mb-1 block text-xs font-medium text-ink-600">Into session</label>
              <select id="promote-session" className={fieldStyles} value={targetSessionId}
                onChange={(e) => setSessionId(e.target.value)}>
                {later.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </div>
            <div>
              <label htmlFor="promote-class" className="mb-1 block text-xs font-medium text-ink-600">Class</label>
              <select id="promote-class" className={fieldStyles} value={targetClassId}
                onChange={(e) => {
                  setClassId(e.target.value)
                  setSectionId('')
                }}>
                {(classes.data ?? []).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </div>
            <div>
              <label htmlFor="promote-section" className="mb-1 block text-xs font-medium text-ink-600">Section</label>
              <select id="promote-section" className={fieldStyles} value={targetSectionId}
                onChange={(e) => setSectionId(e.target.value)}>
                {(targetClass?.sections ?? []).map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </div>
          </div>

          <fieldset>
            <legend className="mb-2 text-sm font-medium text-ink-700">
              Students ({chosen.length} of {roster.length} ticked)
            </legend>
            <ul className="max-h-64 divide-y divide-ink-100 overflow-auto rounded-md border border-ink-200">
              {roster.map((e) => (
                <li key={e.studentId}>
                  <label className="flex items-center gap-3 px-3 py-2 text-sm">
                    <input
                      type="checkbox"
                      className="size-4 rounded border-ink-300 text-brand-600"
                      checked={!unticked.has(e.studentId)}
                      onChange={(ev) =>
                        setUnticked((prev) => {
                          const next = new Set(prev)
                          if (ev.target.checked) next.delete(e.studentId)
                          else next.add(e.studentId)
                          return next
                        })
                      }
                    />
                    <span className="text-ink-900">{e.studentName}</span>
                    <span className="text-xs text-ink-500">{e.admissionNumber}</span>
                  </label>
                </li>
              ))}
            </ul>
            <p className="mt-1.5 text-xs text-ink-500">Untick anyone who is staying in {thisClass?.name ?? 'this class'}.</p>
          </fieldset>
        </div>
      )}
    </Modal>
  )
}
