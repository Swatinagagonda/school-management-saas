import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, FileCheck2, Plus, Send } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchClasses, fetchCurriculum, fetchSubjects } from '@/api/endpoints/academics'
import {
  addExamSchedule,
  createExam,
  deleteExam,
  deleteExamSchedule,
  fetchExamSchedules,
  fetchExams,
  publishExam,
} from '@/api/endpoints/exams'
import type { ExamResponse, ExamStatus, ExamType } from '@/api/types'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { PrintLink } from '@/features/finance/print/PrintLink'
import { cn } from '@/lib/cn'
import { localToday, showDate } from '@/lib/dates'
import { ExamSteps } from './ExamSteps'
import { MarksheetSettingsCard } from './MarksheetSettingsCard'

const STATUS_TONES: Record<ExamStatus, BadgeTone> = {
  DRAFT: 'neutral',
  SCHEDULED: 'info',
  ONGOING: 'warning',
  COMPLETED: 'brand',
  PUBLISHED: 'success',
}

const TYPES: ExamType[] = ['TEST', 'QUIZ', 'MIDTERM', 'FINAL', 'PRACTICAL']

function today(): string {
  return localToday()
}

/**
 * Exams and their papers.
 *
 * Marks-entry progress is shown on every exam because it is what an
 * administrator needs before publishing: releasing results with a subject
 * missing tells those families their child has no mark for it.
 */
export function ExamsPage() {
  const confirm = useConfirm()
  const toast = useToast()
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canManage = can('exam:manage')
  const canPublish = can('marks:publish')

  const [expanded, setExpanded] = useState<string | null>(null)
  const [showExamForm, setShowExamForm] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const [name, setName] = useState('')
  const [examType, setExamType] = useState<ExamType>('MIDTERM')
  const [startDate, setStartDate] = useState(today())
  const [endDate, setEndDate] = useState(today())
  // The end date follows the start date until the reader changes it themselves (owner, 2026-11-01): most
  // exams are entered start first, and an end left at today sat before the start.
  const [endChanged, setEndChanged] = useState(false)

  function chooseStart(value: string) {
    setStartDate(value)
    // Following the start; or, once changed, never left before it.
    if (!endChanged || (value && endDate && endDate < value)) setEndDate(value)
  }

  const [paperClassId, setPaperClassId] = useState('')
  const [paperSubjectId, setPaperSubjectId] = useState('')
  const [paperDate, setPaperDate] = useState(today())
  const [paperMax, setPaperMax] = useState('100')
  const [paperPass, setPaperPass] = useState('40')
  const [paperStart, setPaperStart] = useState('')
  const [paperEnd, setPaperEnd] = useState('')
  const [paperRoom, setPaperRoom] = useState('')
  // The subject was picked for the reader after a paper was added (the next one without a paper); said so.
  const [subjectPicked, setSubjectPicked] = useState(false)
  // The marks were filled in from the subject's own settings (Classes > Subjects); said so.
  const [marksFilled, setMarksFilled] = useState(false)
  const [admitClassId, setAdmitClassId] = useState('')

  const examsQuery = useQuery({ queryKey: ['exams'], queryFn: fetchExams })
  const classesQuery = useQuery({
    queryKey: ['academics', 'classes'],
    queryFn: fetchClasses,
    enabled: canManage,
  })
  const subjectsQuery = useQuery({
    queryKey: ['academics', 'subjects'],
    queryFn: fetchSubjects,
    enabled: canManage,
  })
  const schedulesQuery = useQuery({
    queryKey: ['exams', expanded, 'schedules'],
    queryFn: () => fetchExamSchedules(expanded!),
    enabled: Boolean(expanded),
  })
  // The chosen class's own subjects (Classes > Subjects), so a paper is offered only for what the class studies.
  const curriculumQuery = useQuery({
    queryKey: ['academics', 'curriculum', paperClassId],
    queryFn: () => fetchCurriculum(paperClassId),
    enabled: canManage && Boolean(paperClassId),
  })
  /**
   * The subjects a new paper may be for: the class's own, less those already in this exam for that class
   * (owner, 2026-11-01). If the class's subjects cannot be read, every subject, as before, less the same.
   */
  function openSubjects(scheduledAlso: string[] = []) {
    const scheduled = new Set([
      ...(schedulesQuery.data ?? []).filter((p) => p.classId === paperClassId).map((p) => p.subjectId),
      ...scheduledAlso,
    ])
    const all = curriculumQuery.isSuccess
      ? curriculumQuery.data.map((c) => ({ id: c.subjectId, name: c.subjectName }))
      : (subjectsQuery.data ?? []).map((sub) => ({ id: sub.id, name: sub.name }))
    return all.filter((sub) => !scheduled.has(sub.id))
  }
  const subjectOptions = paperClassId ? openSubjects() : []

  /** The class's stored maximum and passing marks for a subject, when it has them. */
  function storedMarks(subjectId: string) {
    const item = curriculumQuery.isSuccess ? curriculumQuery.data.find((c) => c.subjectId === subjectId) : undefined
    return item && item.maxMarks > 0 ? { max: String(item.maxMarks), pass: String(item.passingMarks) } : null
  }

  /**
   * A subject chosen, by the reader or for them: its stored marks fill the boxes, still editable (owner,
   * 2026-11-01). Without stored marks the boxes keep what they hold.
   */
  function chooseSubject(subjectId: string, picked: boolean) {
    setPaperSubjectId(subjectId)
    setSubjectPicked(picked && Boolean(subjectId))
    const marks = subjectId ? storedMarks(subjectId) : null
    if (marks) {
      setPaperMax(marks.max)
      setPaperPass(marks.pass)
    }
    setMarksFilled(Boolean(marks))
  }
  const paperClassName = classesQuery.data?.find((c) => c.id === paperClassId)?.name

  const invalidate = () => void queryClient.invalidateQueries({ queryKey: ['exams'] })

  const saveExam = useMutation({
    mutationFn: () => createExam({ name, examType, startDate, endDate }),
    onSuccess: (created) => {
      invalidate()
      setShowExamForm(false)
      setName('')
      setEndChanged(false)
      // Straight on to its papers (owner, 2026-11-01): the new exam opens on its Add paper form.
      togglePapers(created)
      window.setTimeout(() => {
        const firstBox = document.querySelector<HTMLSelectElement>('select[aria-label="Class"]')
        firstBox?.scrollIntoView?.({ block: 'center' })
        firstBox?.focus()
      }, 50)
    },
  })

  const addPaper = useMutation({
    mutationFn: () =>
      addExamSchedule(expanded!, {
        classId: paperClassId,
        subjectId: paperSubjectId,
        examDate: paperDate,
        startTime: paperStart || undefined,
        endTime: paperEnd || undefined,
        room: paperRoom.trim() || undefined,
        maxMarks: paperMax,
        passingMarks: paperPass,
      }),
    onSuccess: () => {
      invalidate()
      // Class, date, times and room stay as they were; the next subject without a paper is picked, with its
      // own stored marks.
      const next = openSubjects([paperSubjectId])[0]
      chooseSubject(next?.id ?? '', true)
    },
  })

  /** Opens an exam's papers; a new paper's date starts at the exam's first day. */
  function togglePapers(exam: ExamResponse) {
    if (expanded === exam.id) {
      setExpanded(null)
      return
    }
    setExpanded(exam.id)
    setPaperDate(exam.startDate)
    setPaperSubjectId('')
    setSubjectPicked(false)
    setMarksFilled(false)
  }

  const removePaper = useMutation({ mutationFn: deleteExamSchedule, onSuccess: invalidate })
  const publish = useMutation({ mutationFn: publishExam, onSuccess: invalidate })
  const removeExam = useMutation({ mutationFn: deleteExam, onSuccess: invalidate })

  /**
   * Runs an action, reporting failure in the page's error banner.
   *
   * Failures stay inline rather than becoming toasts: they belong next to the
   * exam they are about, and a toast disappears before someone has finished
   * reading why a publish was refused. `onSuccess` is where the toast goes --
   * an action that worked leaves no other trace.
   */
  async function run(action: () => Promise<unknown>, fallback: string, onSuccess?: string) {
    setError(null)
    try {
      await action()
      if (onSuccess) toast.success(onSuccess)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : fallback)
    }
  }

  async function onPublish(exam: ExamResponse) {
    const confirmed = await confirm({
      title: `Publish ${exam.name}?`,
      description:
        'Results become visible to families and marks become read-only. ' +
        'This cannot be undone.',
      confirmLabel: 'Publish results',
    })
    if (!confirmed) return

    await run(
      () => publish.mutateAsync(exam.id),
      'Could not publish this exam.',
      `${exam.name} published.`,
    )
  }


  return (
    <PageContainer width="wide">
      <PageHeader
        title="Exams"
        description="Set up exams, schedule papers, and release results."
        action={
          canManage ? (
            <Button
              onClick={() => setShowExamForm((open) => !open)}
              leftIcon={<Plus className="size-4" aria-hidden="true" />}
            >
              New exam
            </Button>
          ) : undefined
        }
      />

      {/* Where this exam stands: creating it, then its papers; onwards to marks once it has papers. */}
      <ExamSteps
        current={showExamForm || (examsQuery.data?.length ?? 0) === 0 ? 1 : 2}
        next={expanded && (schedulesQuery.data?.length ?? 0) > 0 && can('marks:enter')
          ? { label: 'Enter marks', to: `/exams/marks?examId=${expanded}` }
          : undefined}
      />

      {error && (
        <div
          role="alert"
          className="mb-4 flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
        >
          <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{error}</span>
        </div>
      )}

      {showExamForm && canManage && (
        <Card className="mb-6">
          <CardHeader title="New exam" />
          <CardBody className="space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-1.5">
                <label htmlFor="name" className="block text-sm font-medium text-ink-700">
                  Name
                </label>
                <input
                  id="name"
                  className={fieldStyles}
                  placeholder="e.g. Unit Test 1, Half Yearly"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                />
              </div>
              <div className="space-y-1.5">
                <label htmlFor="type" className="block text-sm font-medium text-ink-700">
                  Type
                </label>
                <select
                  id="type"
                  className={fieldStyles}
                  value={examType}
                  onChange={(e) => setExamType(e.target.value as ExamType)}
                >
                  {TYPES.map((t) => (
                    <option key={t} value={t}>
                      {t.charAt(0) + t.slice(1).toLowerCase()}
                    </option>
                  ))}
                </select>
              </div>
              <div className="space-y-1.5">
                <label htmlFor="start" className="block text-sm font-medium text-ink-700">
                  Starts
                </label>
                <input
                  id="start"
                  type="date"
                  className={fieldStyles}
                  value={startDate}
                  onChange={(e) => chooseStart(e.target.value)}
                />
              </div>
              <div className="space-y-1.5">
                <label htmlFor="end" className="block text-sm font-medium text-ink-700">
                  Ends
                </label>
                <input
                  id="end"
                  type="date"
                  className={fieldStyles}
                  value={endDate}
                  min={startDate || undefined}
                  aria-describedby={endChanged ? undefined : 'end-hint'}
                  onChange={(e) => {
                    setEndDate(e.target.value)
                    setEndChanged(true)
                  }}
                />
                {!endChanged && (
                  <p id="end-hint" className="text-xs text-ink-500">
                    Follows the start date until you change it.
                  </p>
                )}
              </div>
            </div>
            <div className="flex justify-end gap-3">
              <Button variant="secondary" onClick={() => setShowExamForm(false)}>
                Cancel
              </Button>
              <Button
                disabled={!name}
                isLoading={saveExam.isPending}
                onClick={() => void run(() => saveExam.mutateAsync(), 'Could not create this exam.')}
              >
                Create exam
              </Button>
            </div>
          </CardBody>
        </Card>
      )}

      {examsQuery.isPending && (
        <Card>
          <CardBody className="p-0">
            <TableSkeleton rows={4} columns={4} />
          </CardBody>
        </Card>
      )}

      {examsQuery.isError && (
        <Card>
          <CardBody className="p-0">
            <ErrorState
              message={
                examsQuery.error instanceof ApiError
                  ? examsQuery.error.message
                  : 'An unexpected error occurred.'
              }
              onRetry={() => void examsQuery.refetch()}
            />
          </CardBody>
        </Card>
      )}

      {examsQuery.data && examsQuery.data.length === 0 && (
        <Card>
          <CardBody className="p-0">
            <EmptyState
              icon={<FileCheck2 className="size-6" aria-hidden="true" />}
              title="No exams yet"
              description="Create an exam, schedule its papers, then enter marks."
              action={
                canManage ? (
                  <Button onClick={() => setShowExamForm(true)}>New exam</Button>
                ) : undefined
              }
            />
          </CardBody>
        </Card>
      )}

      {examsQuery.data && examsQuery.data.length > 0 && (
        <div className="space-y-4">
          {examsQuery.data.map((exam) => (
            <Card key={exam.id}>
              <CardBody>
                <div className="flex flex-wrap items-center gap-3">
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2">
                      <h2 className="text-sm font-semibold text-ink-900">{exam.name}</h2>
                      <Badge tone={STATUS_TONES[exam.status]}>
                        {exam.status.toLowerCase()}
                      </Badge>
                    </div>
                    <p className="mt-0.5 text-xs text-ink-500">
                      {exam.examType.toLowerCase()} · {showDate(exam.startDate)} to {showDate(exam.endDate)} ·{' '}
                      {exam.paperCount} paper{exam.paperCount === 1 ? '' : 's'} ·{' '}
                      {exam.marksEntered} of {exam.marksExpected} marks entered
                    </p>
                  </div>

                  <div className="flex flex-wrap gap-2">
                    <Button
                      variant="secondary"
                      size="sm"
                      onClick={() => togglePapers(exam)}
                    >
                      {expanded === exam.id ? 'Hide papers' : 'Papers'}
                    </Button>
                    <Link to={`/exams/results?examId=${exam.id}`}>
                      <Button variant="secondary" size="sm">
                        Results
                      </Button>
                    </Link>
                    {canPublish && !exam.published && (
                      <Button
                        size="sm"
                        leftIcon={<Send className="size-3.5" aria-hidden="true" />}
                        onClick={() => void onPublish(exam)}
                      >
                        Publish
                      </Button>
                    )}
                    {canManage && !exam.published && (
                      <Button
                        variant="dangerGhost"
                        size="sm"
                        onClick={() => {
                          void (async () => {
                            const confirmed = await confirm({
                              title: `Delete ${exam.name}?`,
                              description: 'Its papers are deleted with it.',
                              confirmLabel: 'Delete exam',
                              tone: 'danger',
                            })
                            if (!confirmed) return
                            await run(
                              () => removeExam.mutateAsync(exam.id),
                              'Could not delete this exam.',
                              `${exam.name} deleted.`,
                            )
                          })()
                        }}
                      >
                        Delete
                      </Button>
                    )}
                  </div>
                </div>

                {expanded === exam.id && (
                  <div className="mt-4 border-t border-ink-200 pt-4">
                    {canManage && !exam.published && (
                      <div className="mb-4 grid gap-3 sm:grid-cols-5">
                        <select
                          aria-label="Class"
                          className={fieldStyles}
                          value={paperClassId}
                          onChange={(e) => {
                            setPaperClassId(e.target.value)
                            setPaperSubjectId('')
                            setSubjectPicked(false)
                            setMarksFilled(false)
                          }}
                        >
                          <option value="">Class</option>
                          {classesQuery.data?.map((c) => (
                            <option key={c.id} value={c.id}>
                              {c.name}
                            </option>
                          ))}
                        </select>
                        <select
                          aria-label="Subject"
                          className={fieldStyles}
                          value={paperSubjectId}
                          disabled={!paperClassId}
                          onChange={(e) => chooseSubject(e.target.value, false)}
                        >
                          <option value="">Subject</option>
                          {subjectOptions.map((s) => (
                            <option key={s.id} value={s.id}>
                              {s.name}
                            </option>
                          ))}
                        </select>
                        <input
                          aria-label="Exam date"
                          type="date"
                          className={fieldStyles}
                          value={paperDate}
                          onChange={(e) => setPaperDate(e.target.value)}
                        />
                        <input
                          aria-label="Maximum marks"
                          className={fieldStyles}
                          inputMode="decimal"
                          placeholder="Max"
                          value={paperMax}
                          onChange={(e) => {
                            setPaperMax(e.target.value)
                            setMarksFilled(false)
                          }}
                        />
                        <div className="flex gap-2">
                          <input
                            aria-label="Passing marks"
                            className={fieldStyles}
                            inputMode="decimal"
                            placeholder="Pass"
                            value={paperPass}
                            onChange={(e) => {
                              setPaperPass(e.target.value)
                              setMarksFilled(false)
                            }}
                          />
                          <Button
                            size="sm"
                            disabled={!paperClassId || !paperSubjectId}
                            isLoading={addPaper.isPending}
                            onClick={() =>
                              void run(() => addPaper.mutateAsync(), 'Could not add this paper.')
                            }
                          >
                            Add
                          </Button>
                        </div>
                      </div>
                    )}

                    {canManage && !exam.published && (
                      <div className="-mt-1 mb-4 grid gap-3 sm:grid-cols-5">
                        <input
                          aria-label="Starts at"
                          type="time"
                          className={fieldStyles}
                          value={paperStart}
                          onChange={(e) => setPaperStart(e.target.value)}
                        />
                        <input
                          aria-label="Ends at"
                          type="time"
                          className={fieldStyles}
                          value={paperEnd}
                          onChange={(e) => setPaperEnd(e.target.value)}
                        />
                        <input
                          aria-label="Room"
                          className={fieldStyles}
                          placeholder="Room (optional)"
                          maxLength={50}
                          value={paperRoom}
                          onChange={(e) => setPaperRoom(e.target.value)}
                        />
                      </div>
                    )}

                    {canManage && !exam.published && paperClassId && (subjectPicked || marksFilled || subjectOptions.length === 0) && (
                      <p className="-mt-1 mb-4 text-xs text-ink-600" data-testid="paper-note">
                        {subjectOptions.length === 0
                          ? `Every subject of ${paperClassName ?? 'this class'} has a paper in this exam.`
                          : subjectPicked
                            ? `Next subject filled in: ${subjectOptions.find((o) => o.id === paperSubjectId)?.name}${marksFilled ? `, with its marks (${paperMax}, pass at ${paperPass})` : ''}. Class, date and times are kept. Change any of them above.`
                            : `Marks filled in from ${subjectOptions.find((o) => o.id === paperSubjectId)?.name}'s settings: ${paperMax}, pass at ${paperPass}. Change them above.`}
                      </p>
                    )}

                    {canManage && exam.paperCount > 0 && (
                      <div className="mb-4 flex flex-wrap items-center gap-2 rounded-lg bg-ink-50 px-3 py-2">
                        <span className="text-xs font-medium text-ink-600">Print</span>
                        <PrintLink to={`/print/exam-timetable/${exam.id}`} label="Date sheet" />
                        <select
                          aria-label="Admit cards for class"
                          className={cn(fieldStyles, 'w-40 py-1.5')}
                          value={admitClassId}
                          onChange={(e) => setAdmitClassId(e.target.value)}
                        >
                          <option value="">Admit cards for…</option>
                          {classesQuery.data?.map((c) => (
                            <option key={c.id} value={c.id}>
                              {c.name}
                            </option>
                          ))}
                        </select>
                        {admitClassId && (
                          <PrintLink to={`/print/admit-cards/${exam.id}?classId=${admitClassId}`} label="Admit cards" />
                        )}
                      </div>
                    )}

                    {schedulesQuery.data && schedulesQuery.data.length === 0 && (
                      <p className="text-sm text-ink-500">
                        No papers yet. Add one above; the subject must be in that class's
                        curriculum.
                      </p>
                    )}

                    <ul className="divide-y divide-ink-200">
                      {schedulesQuery.data?.map((paper) => (
                        <li key={paper.id} className="flex items-center gap-3 py-2.5">
                          <div className="min-w-0 flex-1">
                            <p className="truncate text-sm text-ink-900">
                              {paper.className} — {paper.subjectName}
                            </p>
                            <p className="text-xs text-ink-500">
                              {showDate(paper.examDate)}
                              {paper.startTime ? ` ${paper.startTime.slice(0, 5)}` : ''}
                              {paper.endTime ? `–${paper.endTime.slice(0, 5)}` : ''}
                              {paper.room ? ` · ${paper.room}` : ''} · out of {paper.maxMarks}, pass at{' '}
                              {paper.passingMarks} · {paper.marksEntered} entered
                            </p>
                          </div>
                          <Link
                            to={`/exams/marks?examId=${exam.id}&scheduleId=${paper.id}`}
                          >
                            <Button variant="secondary" size="sm">
                              Enter marks
                            </Button>
                          </Link>
                          {canManage && !exam.published && (
                            <Button
                              variant="dangerGhost"
                              size="sm"
                              onClick={() =>
                                void run(
                                  () => removePaper.mutateAsync(paper.id),
                                  'Could not remove this paper.',
                                )
                              }
                            >
                              Remove
                            </Button>
                          )}
                        </li>
                      ))}
                    </ul>
                  </div>
                )}
              </CardBody>
            </Card>
          ))}
        </div>
      )}

      {canManage && <MarksheetSettingsCard />}
    </PageContainer>
  )
}
