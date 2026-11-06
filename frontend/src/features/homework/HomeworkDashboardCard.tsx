import { useQuery } from '@tanstack/react-query'
import { BookOpenCheck, Check, Plus } from 'lucide-react'
import { Link } from 'react-router-dom'
import { fetchHomeworkSummary } from '@/api/endpoints/homework'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'

/**
 * The teacher's dashboard card (owner, 2026-11-06): homework they posted this week and a Post homework
 * button. A class teacher also sees today's subjects on their class's timetable, each marked set or not.
 */
export function HomeworkDashboardCard() {
  const query = useQuery({ queryKey: ['homework', 'summary'], queryFn: fetchHomeworkSummary })
  const summary = query.data
  if (!summary) return null
  const count = summary.postedThisWeek

  return (
    <Card data-testid="homework-card">
      <CardHeader
        icon={<BookOpenCheck className="size-[18px]" aria-hidden="true" />}
        title="Homework"
        description={count === 0 ? 'None posted this week yet.' : `${count} posted by you this week.`}
        action={
          <Link
            to="/homework?post=1"
            className="inline-flex min-h-9 items-center gap-1.5 rounded-lg bg-brand-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-brand-700"
          >
            <Plus className="size-4" aria-hidden="true" />
            Post homework
          </Link>
        }
      />
      {summary.classToday.length > 0 && (
        <CardBody className="space-y-4">
          {summary.classToday.map((c) => {
            const set = c.subjects.filter((s) => s.set).length
            return (
              <div key={c.sectionName}>
                <p className="mb-2 text-sm font-medium text-ink-800">
                  {c.sectionName}, today
                  {c.subjects.length > 0 && (
                    <span className="font-normal text-ink-500"> · {set} of {c.subjects.length} subjects set</span>
                  )}
                </p>
                {c.subjects.length === 0 ? (
                  <p className="text-sm text-ink-500">No lessons on the timetable today.</p>
                ) : (
                  <ul className="flex flex-wrap gap-1.5">
                    {c.subjects.map((s) => (
                      <li key={s.subjectName}>
                        <Badge tone={s.set ? 'success' : 'neutral'}>
                          {s.set && <Check className="size-3" aria-hidden="true" />}
                          {s.subjectName}
                          <span className="sr-only">{s.set ? ': set' : ': not set yet'}</span>
                        </Badge>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            )
          })}
          <Link to="/homework?view=week" className="inline-block text-sm font-medium text-brand-700 hover:underline">
            See the week
          </Link>
        </CardBody>
      )}
    </Card>
  )
}
