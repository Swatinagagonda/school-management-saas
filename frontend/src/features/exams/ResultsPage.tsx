import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Award, Layers, Send, Trophy } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchSections } from '@/api/endpoints/academics'
import { fetchClassResults, fetchCorrections, fetchExams, publishExam } from '@/api/endpoints/exams'
import type { MarkCorrectionEntry, StudentResultResponse } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { ClassTeacherRemarksCard } from './ClassTeacherRemarksCard'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { PrintLink } from '@/features/finance/print/PrintLink'
import { readExamChoice, rememberExamChoice } from '@/lib/examChoice'
import { ExamSteps } from './ExamSteps'
import { CombinedResultDialog } from './CombinedResultDialog'
import { CorrectionHistoryDialog, CorrectMarkDialog } from './CorrectMarkDialog'
import { outcomeCounts } from './marksText'
import { byPosition, INCOMPLETE_NOTE, OUTCOME_LABELS, OUTCOME_TONES } from './outcome'
import { useConfirmPublish } from './publishCheck'

/**
 * Ranked results for one section.
 *
 * Everything shown here is derived on the server from the marks — no total or
 * rank is stored anywhere, so this table can never disagree with the grid the
 * marks were typed into.
 */
export function ResultsPage() {
  const [params, setParams] = useSearchParams()

  const examId = params.get('examId') ?? ''
  const sectionId = params.get('sectionId') ?? ''

  const examsQuery = useQuery({ queryKey: ['exams'], queryFn: fetchExams })
  const sectionsQuery = useQuery({
    queryKey: ['academics', 'sections'],
    queryFn: fetchSections,
  })

  const resultsQuery = useQuery({
    queryKey: ['exams', 'results', examId, sectionId],
    queryFn: () => fetchClassResults(examId, sectionId),
    enabled: Boolean(examId && sectionId),
  })

  const { user, can } = useAuth()
  const canCorrect = can('marks:correct')
  const canPublish = can('marks:publish')
  const queryClient = useQueryClient()
  const toast = useToast()
  const confirmPublish = useConfirmPublish()
  const publish = useMutation({
    mutationFn: publishExam,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['exams'] }),
  })

  // Arriving with nothing chosen (owner, 2026-11-01): the reader's last exam and section while signed in, or
  // else the only exam there is. Shown below the pickers, and changed there like any choice.
  const [openedEmpty] = useState(() => !params.get('examId'))
  const [lastChoice] = useState(() => readExamChoice(user?.id))
  const [chose, setChose] = useState(false)
  const exams = examsQuery.data
  const started = useRef(false)
  useEffect(() => {
    if (started.current || !exams) return
    started.current = true
    if (examId) return
    const last = lastChoice.examId && exams.some((e) => e.id === lastChoice.examId) ? lastChoice : null
    const pick = last?.examId ?? (exams.length === 1 ? exams[0]!.id : null)
    if (!pick) return
    setParams((current) => {
      const next = new URLSearchParams(current)
      next.set('examId', pick)
      if (last?.sectionId && !next.get('sectionId')) next.set('sectionId', last.sectionId)
      return next
    })
  }, [exams, examId, lastChoice, setParams])
  const exam = exams?.find((e) => e.id === examId)
  const section = sectionsQuery.data?.find((s) => s.id === sectionId)
  const chosenFor =
    !chose && openedEmpty && exam
      ? lastChoice.examId === exam.id
        ? `Your last choice: ${exam.name}${section && lastChoice.sectionId === section.id ? ` · ${section.displayName}` : ''}.`
        : exams?.length === 1 ? `Filled in for you: ${exam.name}, the only exam.` : null
      : null

  useEffect(() => {
    if (examId || sectionId) rememberExamChoice(user?.id, { ...(examId ? { examId } : {}), ...(sectionId ? { sectionId } : {}) })
  }, [examId, sectionId, user?.id])

  async function onPublish() {
    if (!exam || !(await confirmPublish(exam))) return
    try {
      await publish.mutateAsync(exam.id)
      toast.success(`${exam.name} published.`)
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not publish this exam.')
    }
  }
  const [correcting, setCorrecting] = useState<StudentResultResponse | null>(null)
  const [history, setHistory] = useState<StudentResultResponse | null>(null)
  const [combining, setCombining] = useState(false)
  const published = Boolean(resultsQuery.data?.published)
  const correctionsQuery = useQuery({
    queryKey: ['exams', 'corrections', examId],
    queryFn: () => fetchCorrections(examId),
    enabled: published,
  })
  const correctionsFor = (studentId: string): MarkCorrectionEntry[] =>
    (correctionsQuery.data ?? []).filter((c) => c.studentId === studentId)

  /** A published result's corrections: a quiet tag for the history, and Correct for an admin. */
  function corrections(row: StudentResultResponse) {
    const entries = correctionsFor(row.studentId)
    return (
      <>
        {entries.length > 0 && (
          <button
            type="button"
            onClick={() => setHistory(row)}
            className="rounded-full"
            aria-label={`Corrections for ${row.studentName}`}
          >
            <Badge tone="info">Corrected</Badge>
          </button>
        )}
        {canCorrect && (
          <button
            type="button"
            onClick={() => setCorrecting(row)}
            className="rounded-lg px-2 py-1 text-xs font-medium text-brand-700 hover:bg-brand-50"
            aria-label={`Correct a mark for ${row.studentName}`}
          >
            Correct a mark
          </button>
        )}
      </>
    )
  }

  function setParam(key: string, value: string) {
    setChose(true)
    const next = new URLSearchParams(params)
    next.set(key, value)
    setParams(next)
  }


  const data = resultsQuery.data
  const ranked = data ? byPosition(data.results) : []

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Results"
        description="Totals, grades and positions, computed from the marks entered."
      />

      <ExamSteps current={4} />

      <Card className="mb-6">
        <CardBody>
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="exam" className="block text-sm font-medium text-ink-700">
                Exam
              </label>
              <select
                id="exam"
                className={fieldStyles}
                value={examId}
                onChange={(e) => setParam('examId', e.target.value)}
              >
                <option value="">Choose an exam</option>
                {examsQuery.data?.map((exam) => (
                  <option key={exam.id} value={exam.id}>
                    {exam.name}
                    {exam.published ? ' (published)' : ' (draft)'}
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
                onChange={(e) => setParam('sectionId', e.target.value)}
              >
                <option value="">Choose a section</option>
                {sectionsQuery.data?.map((section) => (
                  <option key={section.id} value={section.id}>
                    {section.displayName}
                  </option>
                ))}
              </select>
            </div>
          </div>
          {chosenFor && (
            <p className="mt-3 text-xs text-ink-600" data-testid="chosen-for-you">
              {chosenFor} Change it above.
            </p>
          )}
        </CardBody>
      </Card>

      {(!examId || !sectionId) && (
        <Card>
          <CardBody className="p-0">
            <EmptyState
              icon={<Award className="size-6" aria-hidden="true" />}
              title="Choose an exam and section"
              description="Pick both above to see ranked results."
            />
          </CardBody>
        </Card>
      )}

      {examId && sectionId && resultsQuery.isPending && (
        <Card>
          <CardBody className="p-0">
            <TableSkeleton rows={6} columns={6} />
          </CardBody>
        </Card>
      )}

      {examId && sectionId && resultsQuery.isError && (
        <Card>
          <CardBody className="p-0">
            <ErrorState
              message={
                resultsQuery.error instanceof ApiError
                  ? resultsQuery.error.message
                  : 'An unexpected error occurred.'
              }
              onRetry={() => void resultsQuery.refetch()}
            />
          </CardBody>
        </Card>
      )}

      {data && data.results.length === 0 && (
        <Card>
          <CardBody className="p-0">
            <EmptyState
              icon={<Award className="size-6" aria-hidden="true" />}
              title="No results"
              description="Either nobody is enrolled, or no papers are scheduled for this class."
            />
          </CardBody>
        </Card>
      )}

      {data && data.results.length > 0 && (
        <>
          <Card className="mb-6">
            <CardBody>
              <div className="flex flex-wrap items-center gap-3">
                <div className="min-w-0 flex-1">
                  <h2 className="text-sm font-semibold text-ink-900">
                    {data.examName} — {data.className} {data.sectionName}
                  </h2>
                  <p className="mt-0.5 text-xs text-ink-500">
                    {outcomeCounts(data.results)} · average {data.classAverage}% · highest{' '}
                    {data.highestPercentage}%
                  </p>
                </div>
                {data.published ? (
                  <>
                    <Badge tone="success">Published</Badge>
                    <PrintLink to={`/print/marksheets/${examId}?sectionId=${sectionId}`} label="Marksheets" />
                    <PrintLink to={`/print/tabulation/${examId}?sectionId=${sectionId}`} label="Result register" />
                  </>
                ) : (
                  <>
                    <Badge tone="warning">Draft — not visible to families · prints once published</Badge>
                    {canPublish && exam && (
                      <Button size="sm" onClick={() => void onPublish()} disabled={publish.isPending}>
                        <Send className="size-4" aria-hidden="true" />
                        Publish
                      </Button>
                    )}
                  </>
                )}
                <Button variant="secondary" size="sm" onClick={() => setCombining(true)}>
                  <Layers className="size-4" aria-hidden="true" />
                  Combined result
                </Button>
              </div>
            </CardBody>
          </Card>

          <Card>
            <CardHeader title="Ranked results" />
            <CardBody className="p-0">
              <>
              {/* Cards on phones. A results sheet is read down the list --
                  who came where, who passed -- so rank and outcome lead, and
                  the six-column table is kept for tablets up. */}
              <ul className="divide-y divide-ink-200 sm:hidden">
                {ranked.map((row) => (
                  <li key={row.studentId} className="px-4 py-3">
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <p className="font-medium text-ink-900">
                          {row.sectionRank != null && (
                            <span className="mr-1.5 inline-flex items-center gap-1 text-ink-600">
                              {row.sectionRank === 1 && (
                                <Trophy
                                  className="size-3.5 text-warning-500"
                                  aria-hidden="true"
                                />
                              )}
                              #{row.sectionRank}
                            </span>
                          )}
                          {row.studentName}
                        </p>
                        <p className="mt-0.5 text-xs text-ink-500">
                          {row.admissionNumber}
                          {row.subjectsAbsent > 0 ? ` · ${row.subjectsAbsent} absent` : ''}
                        </p>
                      </div>
                      <div className="shrink-0 text-right">
                        <p className="font-semibold text-ink-900">{row.percentage}%</p>
                        <p className="text-xs text-ink-500">
                          {row.totalMarks} / {row.totalMaxMarks}
                        </p>
                      </div>
                    </div>

                    <div className="mt-2 flex flex-wrap items-center gap-2">
                      {row.grade ? (
                        <Badge tone="brand">{row.grade}</Badge>
                      ) : (
                        // Marks but no grade: the scale has no band this low,
                        // or none at all. Said, not silently omitted.
                        row.subjectsPassed + row.subjectsFailed > 0 && (
                          <span className="text-xs text-ink-500">No grade</span>
                        )
                      )}
                      {row.outcome === 'NO_MARKS' ? (
                        <span className="text-xs text-ink-500">No marks</span>
                      ) : (
                        <Badge tone={OUTCOME_TONES[row.outcome]}>{OUTCOME_LABELS[row.outcome]}</Badge>
                      )}
                      {data.published && corrections(row)}
                      {data.published && (
                        <PrintLink
                          compact
                          className="ml-auto"
                          to={`/print/marksheets/${examId}?sectionId=${sectionId}&studentId=${row.studentId}`}
                          label={`Marksheet for ${row.studentName}`}
                        />
                      )}
                    </div>
                  </li>
                ))}
              </ul>

              <div className="hidden overflow-x-auto sm:block">
                <table className="w-full border-collapse text-sm">
                  <thead className="bg-ink-50/80">
                    <tr className="border-b border-ink-200 text-left">
                      <th className="px-4 py-2.5 text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">#</th>
                      <th className="px-3 py-2.5 text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">Student</th>
                      <th className="px-3 py-2.5 text-right text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">Total</th>
                      <th className="px-3 py-2.5 text-right text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">%</th>
                      <th className="px-3 py-2.5 text-center text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">Grade</th>
                      <th className="px-4 py-2.5 text-center text-xs font-semibold uppercase tracking-wide text-ink-500 whitespace-nowrap">Result</th>
                      {data.published && (
                        <th className="px-4 py-2.5">
                          <span className="sr-only">Marksheet</span>
                        </th>
                      )}
                    </tr>
                  </thead>
                  <tbody>
                    {ranked.map((row) => (
                      <tr key={row.studentId} className="border-b border-ink-100 transition-colors hover:bg-brand-50/40">
                        <td className="px-4 py-3 text-ink-600">
                          {row.sectionRank == null ? (
                            <span className="text-ink-300">—</span>
                          ) : (
                            <span className="inline-flex items-center gap-1">
                              {row.sectionRank === 1 && (
                                <Trophy
                                  className="size-3.5 text-warning-500"
                                  aria-hidden="true"
                                />
                              )}
                              {row.sectionRank}
                            </span>
                          )}
                        </td>
                        <td className="px-3 py-3">
                          <p className="font-medium text-ink-900">{row.studentName}</p>
                          <p className="text-xs text-ink-500">
                            {row.admissionNumber}
                            {row.subjectsAbsent > 0
                              ? ` · ${row.subjectsAbsent} absent`
                              : ''}
                          </p>
                        </td>
                        <td className="px-3 py-3 text-right text-ink-700">
                          {row.totalMarks} / {row.totalMaxMarks}
                        </td>
                        <td className="px-3 py-3 text-right font-medium text-ink-900">
                          {row.percentage}%
                        </td>
                        <td className="px-3 py-3 text-center">
                          {row.grade ? (
                            <Badge tone="brand">{row.grade}</Badge>
                          ) : (
                            <span className="text-ink-300">—</span>
                          )}
                        </td>
                        <td className="px-4 py-3 text-center">
                          {row.outcome === 'NO_MARKS' ? (
                            <span className="text-xs text-ink-500">No marks</span>
                          ) : (
                            <Badge tone={OUTCOME_TONES[row.outcome]}>{OUTCOME_LABELS[row.outcome]}</Badge>
                          )}
                        </td>
                        {data.published && (
                          <td className="whitespace-nowrap px-4 py-3 text-right">
                            {corrections(row)}
                            <PrintLink
                              compact
                              to={`/print/marksheets/${examId}?sectionId=${sectionId}&studentId=${row.studentId}`}
                              label={`Marksheet for ${row.studentName}`}
                            />
                          </td>
                        )}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              </>
            </CardBody>
          </Card>

          {ranked.length > 0 && ranked.every((row) => !row.grade) && (
            // An empty Grade column otherwise looks like something went wrong.
            <p className="mt-4 rounded-lg border border-info-100 bg-info-50 px-3 py-2 text-sm text-info-700">
              No grades yet: they appear once a grading scale is set up under{' '}
              <Link to="/exams/grading" className="font-medium underline">Grading scale</Link>.
            </p>
          )}
          <ClassTeacherRemarksCard examId={examId} sectionId={sectionId} />
          <p className="mt-4 text-xs text-ink-500">
            Fail in any one subject is a Fail overall. Absent papers are left out of the total, not counted as
            zero. {INCOMPLETE_NOTE} Students with no marks have no position.
          </p>
        </>
      )}
      {correcting && (
        <CorrectMarkDialog examId={examId} row={correcting} onClose={() => setCorrecting(null)} />
      )}
      {history && (
        <CorrectionHistoryDialog
          studentName={history.studentName}
          entries={correctionsFor(history.studentId)}
          onClose={() => setHistory(null)}
        />
      )}
      {combining && data && (
        <CombinedResultDialog
          exams={examsQuery.data ?? []}
          sectionId={sectionId}
          sectionLabel={`${data.className} ${data.sectionName}`}
          students={data.results.map((r) => ({ id: r.studentId, name: r.studentName }))}
          onClose={() => setCombining(false)}
        />
      )}
    </PageContainer>
  )
}
