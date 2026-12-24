import { useQuery } from '@tanstack/react-query'
import { TrendingUp } from 'lucide-react'
import { fetchProgress, scopeKey, type PortalProgress } from '@/api/endpoints/portal'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { EmptyState } from '@/components/ui/States'
import { formatDate } from './format'
import { PortalQuery } from './PortalQuery'
import { usePortalScope } from './usePortalScope'

/**
 * Progress this school year (owner, 2026-12-16, step P5): only this child's own attendance and marks, exam by exam and
 * subject by subject. Never a rank, never another student's marks, never a class average beside the child. Only
 * published exams; an absent paper shows as Absent.
 */
export function ProgressPage() {
  const scope = usePortalScope()
  const query = useQuery({ queryKey: [...scopeKey(scope), 'progress'], queryFn: () => fetchProgress(scope) })
  return (
    <PortalQuery query={query} subject="progress">
      {(p) => <Progress p={p} />}
    </PortalQuery>
  )
}

function Progress({ p }: { p: PortalProgress }) {
  return (
    <div className="space-y-4">
      <Card>
        <CardBody>
          <p className="text-sm text-ink-600">Attendance this school year</p>
          <p className={p.belowMinimum ? 'text-2xl font-semibold text-warning-700' : 'text-2xl font-semibold text-ink-900'}>
            {p.attendance != null ? `${p.attendance}%` : 'Not marked yet'}
          </p>
          {p.belowMinimum && <p className="text-sm text-warning-700">Below the school's minimum of {Number(p.minimum)}%.</p>}
        </CardBody>
      </Card>
      {p.exams.length === 0
        ? <EmptyState title="No results published yet" description="Progress appears here once the school publishes results." icon={<TrendingUp className="size-6" aria-hidden="true" />} />
        : (
          <Card>
            <CardHeader title="Through the year" description="The percentage in each published exam, oldest first." />
            <CardBody className="space-y-3">
              <ul className="space-y-2" aria-label="Percentage in each exam">
                {p.exams.map((e) => (
                  <li key={e.examId} className="text-sm">
                    <div className="flex justify-between">
                      <span className="text-ink-800">{e.examName} <span className="text-xs text-ink-500">{formatDate(e.startDate)}</span></span>
                      <span className="font-semibold text-ink-900">{e.percentage != null ? `${e.percentage}%` : '—'}</span>
                    </div>
                    <div className="mt-1 h-2 rounded-full bg-ink-100" aria-hidden="true">
                      <div className="h-2 rounded-full bg-brand-500" style={{ width: `${Math.min(100, Number(e.percentage ?? 0))}%` }} />
                    </div>
                  </li>
                ))}
              </ul>
            </CardBody>
          </Card>
        )}
      {p.exams.map((e) => (
        <Card key={e.examId}>
          <CardHeader title={e.examName} description={e.percentage != null ? `${e.percentage}% overall` : undefined} />
          <CardBody>
            <ul className="divide-y divide-ink-100 text-sm" aria-label={`${e.examName} by subject`}>
              {e.subjects.map((s) => (
                <li key={s.subjectName} className="flex items-center justify-between gap-3 py-1.5">
                  <span className="text-ink-800">{s.subjectName}</span>
                  <span className={s.passed === false ? 'font-semibold text-danger-700' : 'text-ink-900'}>
                    {s.absent ? 'Absent' : s.marks != null ? `${s.marks} / ${s.maxMarks}` : 'No mark yet'}
                    {s.passed === false ? ' · below the pass mark' : ''}
                  </span>
                </li>
              ))}
            </ul>
          </CardBody>
        </Card>
      ))}
    </div>
  )
}
