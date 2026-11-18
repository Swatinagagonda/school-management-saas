import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, CheckCheck, ClipboardList, Lock } from 'lucide-react'
import { useEffect, useMemo, useRef, useState, type KeyboardEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchSections } from '@/api/endpoints/academics'
import {
  fetchExamSchedules,
  fetchExams,
  fetchMarksSheet,
  saveMarks,
} from '@/api/endpoints/exams'
import type { MarkEntry } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Progress } from '@/components/ui/Progress'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { cn } from '@/lib/cn'
import { readExamChoice, rememberExamChoice } from '@/lib/examChoice'
import { ExamSteps } from './ExamSteps'
import { PapersToMarkCard } from './PapersToMark'
import { usePapersToMark } from './papersToMarkQuery'
import { useSaved } from '@/lib/useSaved'

/** One row's local edit state. Marks stay strings; the server parses them. */
interface Draft {
  marks: string
  absent: boolean
  /** The teacher's comment for this paper, printed on the result. */
  remarks: string
}

/**
 * Entering marks for one paper.
 *
 * Built for a teacher working down a pile of scripts: Tab or Enter moves to the
 * next student, a mark over the maximum is flagged before submitting, and absent
 * is a checkbox rather than a magic value typed into the marks box. Nothing is
 * saved until they say so.
 *
 * Fewest clicks (owner, 2026-11-01): only the paper's own class's sections are
 * offered (one is chosen for you); the only open exam is chosen for you; the last
 * exam and section come back while you stay signed in; "Save and next paper"
 * opens the class's next paper for the same section. Each automatic choice is
 * said in a line, with the dropdown above to change it.
 */
export function MarksEntryPage() {
  const queryClient = useQueryClient()
  const [params, setParams] = useSearchParams()

  const examId = params.get('examId') ?? ''
  const scheduleId = params.get('scheduleId') ?? ''
  const sectionId = params.get('sectionId') ?? ''

  const [drafts, setDrafts] = useState<Record<string, Draft>>({})
  const [error, setError] = useState<string | null>(null)
  const [saved, setSaved] = useState<string | null>(null)
  const { user, can } = useAuth()
  // A teacher's own papers, one click each (owner, 2026-11-01). Only someone with a staff record has any.
  // Only someone who enters marks has papers of their own; the principal reading results does not (2026-11-18).
  const myPapers = usePapersToMark(can('marks:enter') && user?.staffMember === true)
  // What the page had to go on when it opened: no exam in the address, and the reader's last choice.
  const [openedEmpty] = useState(() => !params.get('examId'))
  const [lastChoice] = useState(() => readExamChoice(user?.id))
  // The reader has chosen the exam or the section themselves: no "chosen for you" line for it any more.
  const [choseExam, setChoseExam] = useState(false)
  const [choseSection, setChoseSection] = useState(false)

  const examsQuery = useQuery({ queryKey: ['exams'], queryFn: fetchExams })

  const schedulesQuery = useQuery({
    queryKey: ['exams', examId, 'schedules'],
    queryFn: () => fetchExamSchedules(examId),
    enabled: Boolean(examId),
  })

  const sectionsQuery = useQuery({
    queryKey: ['academics', 'sections'],
    queryFn: fetchSections,
  })

  const sheetQuery = useQuery({
    queryKey: ['exams', 'marks-sheet', scheduleId, sectionId],
    queryFn: () => fetchMarksSheet(scheduleId, sectionId),
    enabled: Boolean(scheduleId && sectionId),
  })

  // Seed from what is already saved, so an existing grid opens showing its
  // real state rather than blank.
  useEffect(() => {
    if (!sheetQuery.data) return
    const seeded: Record<string, Draft> = {}
    for (const row of sheetQuery.data.students) {
      seeded[row.studentId] = {
        marks: row.marksObtained ?? '',
        absent: row.absent,
        remarks: row.remarks ?? '',
      }
    }
    setDrafts(seeded)
    setSaved(null)
  }, [sheetQuery.data])

  const exams = examsQuery.data
  const exam = exams?.find((e) => e.id === examId)
  const papers = schedulesQuery.data
  const paper = papers?.find((p) => p.id === scheduleId)
  // Only the paper's own class's sections: a section of another class has no marks sheet for this paper.
  const sections = (sectionsQuery.data ?? []).filter((s) => !paper || s.classId === paper.classId)
  const section = sections.find((s) => s.id === sectionId)
  // The same class's next paper in this exam, for "Save and next paper".
  const classPapers = paper ? (papers ?? []).filter((p) => p.classId === paper.classId) : []
  const nextPaper = paper ? classPapers[classPapers.indexOf(paper) + 1] : undefined

  // Arriving with nothing chosen: the reader's last exam and section, or else the only exam still open.
  const remembered = lastChoice.examId && exams?.some((e) => e.id === lastChoice.examId) ? lastChoice : null
  const openExams = exams?.filter((e) => !e.published) ?? []
  const started = useRef(false)
  useEffect(() => {
    if (started.current || !exams) return
    started.current = true
    if (examId) return
    const last = lastChoice.examId && exams.some((e) => e.id === lastChoice.examId) ? lastChoice : null
    const open = exams.filter((e) => !e.published)
    const pick = last?.examId ?? (open.length === 1 ? open[0]!.id : null)
    if (!pick) return
    setParams((current) => {
      const next = new URLSearchParams(current)
      next.set('examId', pick)
      if (last?.sectionId) next.set('sectionId', last.sectionId)
      return next
    })
  }, [exams, examId, lastChoice, setParams])
  const examChosenFor =
    !choseExam && openedEmpty && exam
      ? remembered?.examId === exam.id ? 'remembered' : openExams.length === 1 && openExams[0]!.id === exam.id ? 'only-open' : null
      : null

  // A paper chosen: a section from another class goes, and a class with one section has it chosen.
  const paperClassId = paper?.classId
  const ownSections = paperClassId && sectionsQuery.data ? sectionsQuery.data.filter((s) => s.classId === paperClassId) : null
  useEffect(() => {
    if (!paperClassId || !sectionsQuery.data) return
    const own = sectionsQuery.data.filter((s) => s.classId === paperClassId)
    if (sectionId && own.some((s) => s.id === sectionId)) return
    // Nothing to change: no section chosen and more than one to choose from.
    if (!sectionId && own.length !== 1) return
    setParams((current) => {
      const next = new URLSearchParams(current)
      if (own.length === 1) next.set('sectionId', own[0]!.id)
      else next.delete('sectionId')
      return next
    })
  }, [paperClassId, sectionsQuery.data, sectionId, setParams])
  const sectionChosenFor = !choseSection && ownSections?.length === 1 && section?.id === ownSections[0]!.id

  // Remembered while signed in.
  useEffect(() => {
    if (examId || sectionId) rememberExamChoice(user?.id, { ...(examId ? { examId } : {}), ...(sectionId ? { sectionId } : {}) })
  }, [examId, sectionId, user?.id])

  const sheet = sheetQuery.data
  const students = useMemo(() => sheet?.students ?? [], [sheet])
  const maxMarks = sheet ? Number(sheet.maxMarks) : 0

  function update(studentId: string, patch: Partial<Draft>) {
    setDrafts((current) => ({
      ...current,
      [studentId]: { marks: '', absent: false, remarks: '', ...current[studentId], ...patch },
    }))
    setSaved(null)
  }

  /** Flags a mark the server would reject, before the teacher submits. */
  function invalidReason(draft: Draft | undefined): string | null {
    if (!draft || draft.absent) return null
    if (draft.marks === '') return null
    const value = Number(draft.marks)
    if (Number.isNaN(value)) return 'Not a number'
    if (value < 0) return 'Below zero'
    if (value > maxMarks) return `Above ${maxMarks}`
    return null
  }

  const invalidCount = students.filter((row) => invalidReason(drafts[row.studentId])).length
  const enteredCount = students.filter((row) => {
    const draft = drafts[row.studentId]
    return draft && (draft.absent || draft.marks !== '')
  }).length

  const button = useSaved()
  // After saving: "Save and next paper" moves on to this paper.
  const [thenOpen, setThenOpen] = useState<string | null>(null)
  const submit = useMutation({
    mutationFn: () =>
      saveMarks(sectionId, {
        scheduleId,
        // Rows left completely blank are omitted rather than sent as zero:
        // the server would otherwise record a real score of nothing.
        // Annotated as MarkEntry[]: without it TypeScript infers the union
        // from whichever branch it reads first and the absent/marked shapes
        // stop being assignable to each other.
        marks: students.flatMap<MarkEntry>((row) => {
          const draft = drafts[row.studentId]
          if (!draft) return []
          // Remarks travel with the row: saving without them would clear any
          // the teacher had written.
          const remarks = draft.remarks.trim() || undefined
          if (draft.absent) {
            return [{ studentId: row.studentId, absent: true, remarks }]
          }
          if (draft.marks === '') return []
          return [{ studentId: row.studentId, marksObtained: draft.marks, absent: false, remarks }]
        }),
      }),
    onSuccess: (result) => {
      void queryClient.invalidateQueries({ queryKey: ['exams'] })
      button.markSaved()
      setSaved(
        `Saved${sheet ? ` ${sheet.subjectName}` : ''}: ${result.passed} passed, ${result.failed} failed, ${result.absent} absent. ` +
          `Highest ${result.highest}, average ${result.average}.`,
      )
      if (thenOpen) setParam('scheduleId', thenOpen)
      setThenOpen(null)
    },
  })

  async function onSubmit(openNext?: string) {
    setError(null)
    setThenOpen(openNext ?? null)
    try {
      await submit.mutateAsync()
    } catch (err) {
      setThenOpen(null)
      setError(err instanceof ApiError ? err.message : 'Could not save these marks.')
    }
  }

  function setParam(key: string, value: string) {
    const next = new URLSearchParams(params)
    next.set(key, value)
    if (key === 'examId') next.delete('scheduleId')
    setParams(next)
  }

  /** The reader chose for themselves: no "chosen for you" line for that box any more. */
  function choose(key: 'examId' | 'scheduleId' | 'sectionId', value: string) {
    setParam(key, value)
    if (key === 'examId') setChoseExam(true)
    if (key === 'sectionId') setChoseSection(true)
  }

  /** Enter in a marks box moves to the next student's, as Tab does. */
  function nextOnEnter(event: KeyboardEvent<HTMLInputElement>, index: number) {
    if (event.key !== 'Enter') return
    event.preventDefault()
    const boxes = Array.from(document.querySelectorAll<HTMLInputElement>('[data-mark-index]'))
    boxes.slice(index + 1).find((box) => !box.disabled)?.focus()
  }


  return (
    <PageContainer width="wide">
      <PageHeader
        title="Enter marks"
        description="One paper at a time. Re-saving updates the grid; it never duplicates."
      />

      {/* Onwards to the results, with the exam and section already chosen. */}
      <ExamSteps
        current={3}
        next={examId && can('result:read')
          ? { label: 'Release results', to: `/exams/results?examId=${examId}${sectionId ? `&sectionId=${sectionId}` : ''}` }
          : undefined}
      />

      {myPapers.data && myPapers.data.length > 0 && (
        <PapersToMarkCard papers={myPapers.data} currentScheduleId={scheduleId} currentSectionId={sectionId} />
      )}

      <Card className="mb-6">
        <CardBody>
          <div className="grid gap-4 sm:grid-cols-3">
            <div className="space-y-1.5">
              <label htmlFor="exam" className="block text-sm font-medium text-ink-700">
                Exam
              </label>
              <select
                id="exam"
                className={fieldStyles}
                value={examId}
                onChange={(e) => choose('examId', e.target.value)}
              >
                <option value="">Choose an exam</option>
                {examsQuery.data?.map((exam) => (
                  <option key={exam.id} value={exam.id}>
                    {exam.name}
                    {exam.published ? ' (published)' : ''}
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="paper" className="block text-sm font-medium text-ink-700">
                Paper
              </label>
              <select
                id="paper"
                className={fieldStyles}
                value={scheduleId}
                onChange={(e) => choose('scheduleId', e.target.value)}
                disabled={!examId}
              >
                <option value="">Choose a paper</option>
                {schedulesQuery.data?.map((paper) => (
                  <option key={paper.id} value={paper.id}>
                    {paper.className} — {paper.subjectName} (out of {paper.maxMarks})
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="section" className="block text-sm font-medium text-ink-700">
                Section
              </label>
              <select
                id="section"
                className={fieldStyles}
                value={sectionId}
                onChange={(e) => choose('sectionId', e.target.value)}
              >
                <option value="">Choose a section</option>
                {sections.map((section) => (
                  <option key={section.id} value={section.id}>
                    {section.displayName}
                  </option>
                ))}
              </select>
            </div>
          </div>
          {(examChosenFor || sectionChosenFor) && (
            <p className="mt-3 text-xs text-ink-600" data-testid="chosen-for-you">
              {[
                examChosenFor === 'remembered' && exam ? `Your last choice: ${exam.name}${section ? ` · ${section.displayName}` : ''}.` : null,
                examChosenFor === 'only-open' && exam ? `Filled in for you: ${exam.name}, the only exam still open.` : null,
                sectionChosenFor && section && paper ? `${section.displayName} is the only section of ${paper.className}.` : null,
              ].filter(Boolean).join(' ')}{' '}
              Change it above.
            </p>
          )}
        </CardBody>
      </Card>

      {error && (
        <div
          role="alert"
          className="mb-4 flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
        >
          <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{error}</span>
        </div>
      )}

      {saved && (
        <div
          role="status"
          className="mb-4 flex items-start gap-2 rounded-lg border border-success-100 bg-success-50/70 px-3 py-2.5 text-sm text-success-700"
        >
          <CheckCheck className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{saved}</span>
        </div>
      )}

      {(!scheduleId || !sectionId) && (
        <Card>
          <CardBody className="p-0">
            <EmptyState
              icon={<ClipboardList className="size-6" aria-hidden="true" />}
              title="Choose a paper and section"
              description="Pick all three above to load the grid."
            />
          </CardBody>
        </Card>
      )}

      {scheduleId && sectionId && sheetQuery.isPending && (
        <Card>
          <CardBody className="p-0">
            <TableSkeleton rows={6} columns={3} />
          </CardBody>
        </Card>
      )}

      {scheduleId && sectionId && sheetQuery.isError && (
        <Card>
          <CardBody className="p-0">
            <ErrorState
              message={
                sheetQuery.error instanceof ApiError
                  ? sheetQuery.error.message
                  : 'An unexpected error occurred.'
              }
              onRetry={() => void sheetQuery.refetch()}
            />
          </CardBody>
        </Card>
      )}

      {sheet && !sheet.editable && (
        <div className="mb-4 flex items-start gap-2 rounded-lg border border-warning-100 bg-warning-50/70 px-3 py-2.5 text-sm text-warning-700">
          <Lock className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{sheet.lockedReason}</span>
        </div>
      )}

      {sheet && sheet.students.length === 0 && (
        <Card>
          <CardBody className="p-0">
            <EmptyState
              icon={<ClipboardList className="size-6" aria-hidden="true" />}
              title="Nobody enrolled"
              description="This section has no students, so there is no grid to mark."
            />
          </CardBody>
        </Card>
      )}

      {sheet && sheet.students.length > 0 && (
        <div className="mb-3" data-testid="entered-count">
          <p className="mb-1.5 text-sm font-medium text-ink-800">
            {enteredCount} of {students.length} students entered
          </p>
          <Progress value={enteredCount} max={students.length} label={`${enteredCount} of ${students.length} students entered`} size="sm" />
        </div>
      )}

      {sheet && sheet.students.length > 0 && (
        <Card>
          <CardHeader
            title={`${sheet.subjectName} — ${sheet.className} ${sheet.sectionName}`}
            description={`Out of ${sheet.maxMarks}, pass at ${sheet.passingMarks} · ${enteredCount} of ${students.length} entered`}
          />
          <CardBody className="p-0">
            <ul className="divide-y divide-ink-200">
              {students.map((row, index) => {
                const draft = drafts[row.studentId]
                const problem = invalidReason(draft)

                return (
                  <li key={row.studentId} className="flex flex-wrap items-center gap-3 px-5 py-3">
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-medium text-ink-900">
                        {row.studentName}
                      </p>
                      <p className="text-xs text-ink-500">
                        {row.rollNumber ? `Roll ${row.rollNumber} · ` : ''}
                        {row.admissionNumber}
                      </p>
                    </div>

                    <label className="flex items-center gap-2 text-sm text-ink-700">
                      <input
                        type="checkbox"
                        className="size-4 rounded border-ink-300 text-brand-600"
                        disabled={!sheet.editable}
                        checked={draft?.absent ?? false}
                        onChange={(e) =>
                          update(row.studentId, {
                            absent: e.target.checked,
                            marks: e.target.checked ? '' : (draft?.marks ?? ''),
                          })
                        }
                      />
                      Absent
                    </label>

                    <div className="w-28">
                      <input
                        aria-label={`Marks for ${row.studentName}`}
                        data-mark-index={index}
                        onKeyDown={(event) => nextOnEnter(event, index)}
                        enterKeyHint="next"
                        className={cn(
                          'w-full rounded-md border px-3 py-2 text-right text-sm',
                          problem
                            ? 'border-danger-500 bg-danger-50 text-danger-700'
                            : 'border-ink-300 bg-white text-ink-900',
                          draft?.absent && 'bg-ink-100 text-ink-400',
                        )}
                        inputMode="decimal"
                        placeholder="—"
                        disabled={!sheet.editable || (draft?.absent ?? false)}
                        value={draft?.absent ? '' : (draft?.marks ?? '')}
                        onChange={(e) => update(row.studentId, { marks: e.target.value })}
                      />
                      {problem && (
                        <p className="mt-1 text-right text-xs text-danger-700">{problem}</p>
                      )}
                    </div>

                    <div className="w-16 text-right">
                      {row.passed === true && <Badge tone="success">Pass</Badge>}
                      {row.passed === false && <Badge tone="danger">Fail</Badge>}
                    </div>

                    <input
                      aria-label={`Remark for ${row.studentName}`}
                      className="basis-full rounded-md border border-ink-300 bg-white px-3 py-1.5 text-sm text-ink-900 placeholder:text-ink-500 disabled:bg-ink-50"
                      placeholder="Remark (optional), e.g. Good improvement"
                      maxLength={255}
                      disabled={!sheet.editable}
                      value={draft?.remarks ?? ''}
                      onChange={(e) => update(row.studentId, { remarks: e.target.value })}
                    />
                  </li>
                )
              })}
            </ul>
          </CardBody>
        </Card>
      )}

      {sheet && sheet.students.length > 0 && (
        <div className="mt-6 flex flex-wrap items-center justify-between gap-3">
          <p className="text-xs text-ink-500">
            {invalidCount > 0
              ? `${invalidCount} mark(s) are outside 0–${sheet.maxMarks}.`
              : 'Blank rows are left untouched — tick absent to record an absence.'}
          </p>
          <div className="flex flex-wrap items-center gap-2">
            <Button
              variant={nextPaper ? 'secondary' : 'primary'}
              onClick={() => void onSubmit()}
              isLoading={submit.isPending && !thenOpen}
              disabled={!sheet.editable || invalidCount > 0 || enteredCount === 0}
              saved={button.saved}
            >
              Save marks
            </Button>
            {/* The class's next paper, same section: one click instead of choosing it again. */}
            {nextPaper && (
              <Button
                onClick={() => void onSubmit(nextPaper.id)}
                isLoading={submit.isPending && Boolean(thenOpen)}
                disabled={!sheet.editable || invalidCount > 0 || enteredCount === 0}
              >
                Save and next paper ({nextPaper.subjectName})
              </Button>
            )}
          </div>
        </div>
      )}
    </PageContainer>
  )
}
