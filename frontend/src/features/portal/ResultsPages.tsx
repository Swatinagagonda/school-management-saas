import { useQuery } from '@tanstack/react-query'
import { Award, ChevronRight } from 'lucide-react'
import { BackLink } from '@/components/layout/PageHeader'
import { Link, useParams } from 'react-router-dom'
import { fetchResult, fetchResults, scopeKey } from '@/api/endpoints/portal'
import type { ResultOutcome } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState } from '@/components/ui/States'
import { OUTCOME_TONES } from '@/features/exams/outcome'
import { formatDate, humanize } from './format'
import { PortalQuery } from './PortalQuery'
import { scopePath, usePortalScope } from './usePortalScope'

/**
 * Published exams with a result.
 *
 * Only what the server lists, and the server lists only published exams: a
 * result the school has not released does not exist here, not even as a
 * greyed-out row.
 */
export function ResultsListPage() {
  const scope = usePortalScope()
  const query = useQuery({ queryKey: [...scopeKey(scope), 'results'], queryFn: () => fetchResults(scope) })

  return (
    <PortalQuery
      query={query}
      subject="these results"
      isEmpty={(exams) => exams.length === 0}
      empty={
        <EmptyState
          title="No results published yet"
          description="Results appear here once the school publishes them."
          icon={<Award className="size-6" aria-hidden="true" />}
        />
      }
    >
      {(exams) => (
        <Card>
          <ul className="divide-y divide-ink-100">
            {exams.map((exam) => (
              <li key={exam.id}>
                <Link
                  to={`${scopePath(scope)}/results/${exam.id}`}
                  className="flex items-center gap-3 px-5 py-4 hover:bg-ink-50"
                >
                  <div className="min-w-0 flex-1">
                    <p className="truncate font-medium text-ink-900">{exam.name}</p>
                    <p className="text-sm text-ink-500">
                      {humanize(exam.examType)} · {formatDate(exam.startDate)}
                    </p>
                  </div>
                  <ChevronRight className="size-4 shrink-0 text-ink-400" aria-hidden="true" />
                </Link>
              </li>
            ))}
          </ul>
        </Card>
      )}
    </PortalQuery>
  )
}

/**
 * One exam's result.
 *
 * An unpublished exam is a 404 from the server, shown as "not available":
 * the page never learns, and so never shows, that results are coming.
 */
export function ResultDetailPage() {
  const scope = usePortalScope()
  const { examId = '' } = useParams()
  const query = useQuery({
    queryKey: [...scopeKey(scope), 'result', examId],
    queryFn: () => fetchResult(scope, examId),
  })

  return (
    <div className="space-y-4">
      <BackLink to={`${scopePath(scope)}/results`} className="mb-0">
        All results
      </BackLink>

      <PortalQuery query={query} subject="this result">
        {(result) => (
          <>
            <Card>
              <CardBody className="space-y-3">
                <div className="flex flex-wrap items-center gap-2">
                  <h2 className="text-lg font-semibold text-ink-900">{result.examName}</h2>
                  <Badge tone={OUTCOME_TONES[result.outcome]} withDot>
                    {PORTAL_OUTCOME[result.outcome]}
                  </Badge>
                </div>
                <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                  <Stat label="Total" value={`${result.totalMarks} / ${result.totalMaxMarks}`} />
                  <Stat label="Percentage" value={`${result.percentage}%`} />
                  <Stat label="Grade" value={result.grade ?? '—'} />
                  <Stat
                    label="Position in section"
                    value={result.sectionRank ? `${result.sectionRank} of ${result.sectionSize}` : '—'}
                  />
                </dl>
              </CardBody>
            </Card>

            <Card>
              {/* Table from sm up; stacked rows on a phone. */}
              <table className="hidden w-full text-sm sm:table">
                <thead className="border-b border-ink-200 bg-ink-50/80 text-left text-xs uppercase tracking-wide text-ink-500">
                  <tr>
                    <th scope="col" className="px-5 py-2.5 font-semibold">Subject</th>
                    <th scope="col" className="px-5 py-2.5 font-semibold">Marks</th>
                    <th scope="col" className="px-5 py-2.5 font-semibold">Grade</th>
                    <th scope="col" className="px-5 py-2.5 font-semibold">Outcome</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-ink-100">
                  {result.subjects.map((subject) => (
                    <tr key={subject.subjectId}>
                      <td className="px-5 py-3">
                        <span className="font-medium text-ink-900">{subject.subjectName}</span>
                        {subject.remarks && (
                          <span className="mt-0.5 block text-xs text-ink-500">Teacher: {subject.remarks}</span>
                        )}
                      </td>
                      <td className="px-5 py-3">{marks(subject.absent, subject.marksObtained, subject.maxMarks)}</td>
                      <td className="px-5 py-3">{subject.grade ?? '—'}</td>
                      <td className="px-5 py-3">{outcome(subject.absent, subject.passed)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
              <ul className="divide-y divide-ink-100 sm:hidden">
                {result.subjects.map((subject) => (
                  <li key={subject.subjectId} className="flex items-center justify-between gap-3 px-4 py-3">
                    <div>
                      <p className="font-medium text-ink-900">{subject.subjectName}</p>
                      <p className="text-sm text-ink-500">
                        {marks(subject.absent, subject.marksObtained, subject.maxMarks)}
                        {subject.grade && ` · ${subject.grade}`}
                      </p>
                      {subject.remarks && (
                        <p className="text-xs text-ink-500">Teacher: {subject.remarks}</p>
                      )}
                    </div>
                    {outcome(subject.absent, subject.passed)}
                  </li>
                ))}
              </ul>
            </Card>
          </>
        )}
      </PortalQuery>
    </div>
  )
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-md bg-ink-50 px-3 py-2">
      <dt className="text-xs text-ink-500">{label}</dt>
      <dd className="text-base font-semibold text-ink-900">{value}</dd>
    </div>
  )
}

function marks(absent: boolean, obtained: string | null, max: string): string {
  if (absent) return 'Absent'
  return obtained == null ? 'Not entered' : `${obtained} / ${max}`
}

/** The server's outcome, as a parent reads it. */
const PORTAL_OUTCOME: Record<ResultOutcome, string> = {
  PASS: 'Passed',
  FAIL: 'Not passed',
  INCOMPLETE: 'Incomplete -- a paper was missed',
  NO_MARKS: 'No marks yet',
}

function outcome(absent: boolean, passed: boolean | null) {
  if (absent) return <Badge tone="warning">Absent</Badge>
  if (passed == null) return <Badge tone="neutral">Pending</Badge>
  return <Badge tone={passed ? 'success' : 'danger'}>{passed ? 'Pass' : 'Fail'}</Badge>
}
