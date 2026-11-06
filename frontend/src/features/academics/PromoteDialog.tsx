import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchClasses, promoteWithChoices } from '@/api/endpoints/academics'
import { fetchClassResults, fetchExams } from '@/api/endpoints/exams'
import { fetchSessions } from '@/api/endpoints/schoolAdmin'
import type { EnrollmentResponse, PromotionAction, PromotionPlanResult, ResultOutcome, SectionResponse } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'

interface PromoteDialogProps {
  open: boolean
  onClose: () => void
  section: SectionResponse
  roster: EnrollmentResponse[]
}

type Choice = PromotionAction | 'NONE'

const OUTCOME: Record<ResultOutcome, { label: string; tone: BadgeTone }> = {
  PASS: { label: 'Passed', tone: 'success' },
  FAIL: { label: 'Not passed', tone: 'danger' },
  INCOMPLETE: { label: 'Incomplete', tone: 'warning' },
  NO_MARKS: { label: 'No marks', tone: 'neutral' },
}

/**
 * Promote a section into next year, one choice per student (owner, 2026-11-06): move up into the next
 * class, keep in this class (detained), or, from the top class, passed out. A published exam's result only
 * suggests the choice; any student can be changed by hand. A class with no published exam starts everyone on
 * move up. New roll numbers are filled in by name order in each new section, and stay editable. This year's
 * register is not changed -- the school keeps working in the current session until it switches.
 */
export function PromoteDialog({ open, onClose, section, roster }: PromoteDialogProps) {
  const queryClient = useQueryClient()
  const sessions = useQuery({ queryKey: ['settings', 'sessions'], queryFn: fetchSessions, enabled: open })
  const classes = useQuery({ queryKey: ['academics', 'classes'], queryFn: fetchClasses, enabled: open })
  const exams = useQuery({ queryKey: ['exams'], queryFn: fetchExams, enabled: open })
  const current = sessions.data?.find((s) => s.current)
  const later = (sessions.data ?? []).filter((s) => current && s.startDate > current.startDate)
  const thisClass = classes.data?.find((c) => c.id === section.classId)
  // The next class up; none means this is the top class, whose students pass out.
  const nextClass = (classes.data ?? [])
    .filter((c) => thisClass && c.numericLevel > thisClass.numericLevel)
    .sort((a, b) => a.numericLevel - b.numericLevel)[0]
  const topClass = Boolean(classes.data && thisClass && !nextClass)

  const published = (exams.data ?? []).filter((e) => e.published).sort((a, b) => b.startDate.localeCompare(a.startDate))
  const [sessionId, setSessionId] = useState('')
  const [examId, setExamId] = useState<string | null>(null)
  const chosenExamId = examId ?? published[0]?.id ?? ''
  const results = useQuery({
    queryKey: ['exams', 'results', chosenExamId, section.id],
    queryFn: () => fetchClassResults(chosenExamId, section.id),
    enabled: open && Boolean(chosenExamId),
  })
  const outcomeOf = new Map((results.data?.results ?? []).map((r) => [r.studentId, r.outcome]))
  const suggesting = outcomeOf.size > 0

  const sameName = (sections: SectionResponse[] | undefined) =>
    sections?.find((s) => s.name === section.name)?.id ?? sections?.[0]?.id ?? ''
  const [upSection, setUpSection] = useState('')
  const [keepSection, setKeepSection] = useState('')
  const defaultUp = upSection || sameName(nextClass?.sections)
  const defaultKeep = keepSection || sameName(thisClass?.sections)

  const [choices, setChoices] = useState<Record<string, Choice>>({})
  const [sections, setSections] = useState<Record<string, string>>({})
  const [rolls, setRolls] = useState<Record<string, string>>({})
  const [error, setError] = useState<string | null>(null)
  const [result, setResult] = useState<PromotionPlanResult | null>(null)
  const targetSessionId = sessionId || later[0]?.id || ''

  /** The suggestion, unless changed by hand: from the result when there is one, else move up (or pass out). */
  function choiceOf(studentId: string): Choice {
    if (choices[studentId]) return choices[studentId]
    const outcome = outcomeOf.get(studentId)
    if (outcome === 'FAIL' || outcome === 'INCOMPLETE') return 'KEEP'
    return topClass ? 'PASS_OUT' : 'MOVE_UP'
  }
  function sectionOf(studentId: string, choice: Choice): string {
    return sections[studentId] ?? (choice === 'KEEP' ? defaultKeep : defaultUp)
  }

  // New roll numbers: by name order within each new section, unless typed in.
  const byName = [...roster].sort((a, b) => a.studentName.localeCompare(b.studentName))
  const suggestedRoll = new Map<string, string>()
  const counters = new Map<string, number>()
  for (const entry of byName) {
    const choice = choiceOf(entry.studentId)
    if (choice !== 'MOVE_UP' && choice !== 'KEEP') continue
    const target = sectionOf(entry.studentId, choice)
    const next = (counters.get(target) ?? 0) + 1
    counters.set(target, next)
    suggestedRoll.set(entry.studentId, String(next))
  }

  const plan = roster
    .map((entry) => {
      const action = choiceOf(entry.studentId)
      if (action === 'NONE') return null
      if (action === 'PASS_OUT') return { studentId: entry.studentId, action }
      return {
        studentId: entry.studentId,
        action,
        toSectionId: sectionOf(entry.studentId, action),
        rollNumber: (rolls[entry.studentId] ?? suggestedRoll.get(entry.studentId) ?? '').trim() || undefined,
      }
    })
    .filter((choice) => choice !== null)

  const promote = useMutation({
    mutationFn: () => promoteWithChoices({ fromSectionId: section.id, toSessionId: targetSessionId, choices: plan }),
    onSuccess: (r) => {
      setResult(r)
      void queryClient.invalidateQueries({ queryKey: ['academics'] })
      void queryClient.invalidateQueries({ queryKey: ['students'] })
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
    setChoices({})
    setSections({})
    setRolls({})
    onClose()
  }

  const noLaterSession = sessions.isSuccess && later.length === 0
  const counts = { up: 0, keep: 0, out: 0 }
  for (const choice of plan) {
    if (choice.action === 'MOVE_UP') counts.up++
    else if (choice.action === 'KEEP') counts.keep++
    else counts.out++
  }

  return (
    <Modal
      open={open}
      onClose={close}
      size="md"
      title={`Promote ${section.displayName}`}
      description="Choose what happens to each student next year. This year's register is not changed."
      footer={
        result ? (
          <Button onClick={close}>Done</Button>
        ) : (
          <>
            <Button variant="secondary" onClick={close}>Cancel</Button>
            <Button
              isLoading={promote.isPending}
              disabled={noLaterSession || !targetSessionId || plan.length === 0}
              onClick={() => void onPromote()}
            >
              Promote
            </Button>
          </>
        )
      }
    >
      {result ? (
        <div className="space-y-3">
          <Alert
            tone="success"
            title={[
              result.movedUp > 0 && `${result.movedUp} moved up`,
              result.kept > 0 && `${result.kept} kept in ${thisClass?.name ?? 'the same class'}`,
              result.passedOut > 0 && `${result.passedOut} passed out`,
            ].filter(Boolean).join(', ') + ` for ${result.toSessionName}.`}
          />
          {result.skipped.length > 0 && (
            <div>
              <p className="mb-1 text-sm font-medium text-ink-800">Not placed</p>
              <ul className="space-y-1 text-sm text-ink-600">
                {result.skipped.map((s) => (
                  <li key={s.studentId}>{s.studentName ?? 'A student'}: {s.reason}</li>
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

          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <label htmlFor="promote-session" className="mb-1 block text-xs font-medium text-ink-600">Into session</label>
              <select id="promote-session" className={fieldStyles} value={targetSessionId} onChange={(e) => setSessionId(e.target.value)}>
                {later.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </div>
            <div>
              <label htmlFor="promote-exam" className="mb-1 block text-xs font-medium text-ink-600">Suggest from</label>
              <select id="promote-exam" className={fieldStyles} value={chosenExamId} onChange={(e) => setExamId(e.target.value)}>
                {published.length === 0 && <option value="">No published exam</option>}
                {published.map((exam) => <option key={exam.id} value={exam.id}>{exam.name}</option>)}
              </select>
            </div>
            {!topClass && nextClass && (
              <div>
                <label htmlFor="promote-up" className="mb-1 block text-xs font-medium text-ink-600">Moving up into</label>
                <select id="promote-up" className={fieldStyles} value={defaultUp} onChange={(e) => setUpSection(e.target.value)}>
                  {nextClass.sections.map((s) => <option key={s.id} value={s.id}>{s.displayName}</option>)}
                </select>
              </div>
            )}
            <div>
              <label htmlFor="promote-keep" className="mb-1 block text-xs font-medium text-ink-600">Kept in {thisClass?.name ?? 'this class'} into</label>
              <select id="promote-keep" className={fieldStyles} value={defaultKeep} onChange={(e) => setKeepSection(e.target.value)}>
                {(thisClass?.sections ?? []).map((s) => <option key={s.id} value={s.id}>{s.displayName}</option>)}
              </select>
            </div>
          </div>

          <p className="text-xs text-ink-600" data-testid="promote-note">
            {suggesting
              ? `Suggested from ${published.find((e) => e.id === chosenExamId)?.name}: passed moves up, not passed stays. Change anyone below.`
              : `No published result for ${section.displayName}, so everyone starts on ${topClass ? 'Passed out' : 'Move up'}. Change anyone below.`}
            {topClass && ' This is the top class: students who finish it are marked Passed out.'}
          </p>

          <ul className="max-h-80 divide-y divide-ink-100 overflow-auto rounded-md border border-ink-200" aria-label="Students">
            {roster.map((entry) => {
              const choice = choiceOf(entry.studentId)
              const outcome = outcomeOf.get(entry.studentId)
              const placed = choice === 'MOVE_UP' || choice === 'KEEP'
              const options = choice === 'KEEP' ? thisClass?.sections : nextClass?.sections
              return (
                <li key={entry.studentId} className="flex flex-wrap items-center gap-2 px-3 py-2 text-sm" data-testid="promote-row">
                  <span className="min-w-36 flex-1">
                    <span className="block text-ink-900">{entry.studentName}</span>
                    {outcome && <Badge tone={OUTCOME[outcome].tone}>{OUTCOME[outcome].label}</Badge>}
                  </span>
                  <span className="w-40 shrink-0">
                  <select
                    aria-label={`Next year for ${entry.studentName}`}
                    className={fieldStyles}
                    value={choice}
                    onChange={(e) => {
                      setChoices((prev) => ({ ...prev, [entry.studentId]: e.target.value as Choice }))
                      setSections((prev) => {
                        const next = { ...prev }
                        delete next[entry.studentId]
                        return next
                      })
                    }}
                  >
                    {!topClass && <option value="MOVE_UP">Move up</option>}
                    <option value="KEEP">Keep in {thisClass?.name ?? 'class'}</option>
                    {topClass && <option value="PASS_OUT">Passed out</option>}
                    <option value="NONE">Don't place yet</option>
                  </select>
                  </span>
                  {placed && (
                    <>
                      <span className="w-36 shrink-0">
                      <select
                        aria-label={`Section for ${entry.studentName}`}
                        className={fieldStyles}
                        value={sectionOf(entry.studentId, choice)}
                        onChange={(e) => setSections((prev) => ({ ...prev, [entry.studentId]: e.target.value }))}
                      >
                        {(options ?? []).map((s) => <option key={s.id} value={s.id}>{s.displayName}</option>)}
                      </select>
                      </span>
                      <span className="w-16 shrink-0">
                      <input
                        aria-label={`New roll number for ${entry.studentName}`}
                        className={fieldStyles}
                        value={rolls[entry.studentId] ?? suggestedRoll.get(entry.studentId) ?? ''}
                        onChange={(e) => setRolls((prev) => ({ ...prev, [entry.studentId]: e.target.value }))}
                      />
                      </span>
                    </>
                  )}
                </li>
              )
            })}
          </ul>
          <p className="text-xs text-ink-500">
            {counts.up} moving up · {counts.keep} kept · {counts.out} passing out · {roster.length - plan.length} not placed yet.
            Roll numbers are filled in by name order and can be changed.
          </p>
        </div>
      )}
    </Modal>
  )
}
