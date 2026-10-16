import { useQuery } from '@tanstack/react-query'
import { CheckCircle2, ClipboardList, Circle } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchSectionStatus } from '@/api/endpoints/attendance'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { localToday } from '@/lib/dates'

function today(): string {
  return localToday()
}

/**
 * Which registers have been taken today, and which are outstanding.
 *
 * The head teacher's morning question. Every section is listed rather than
 * only the unmarked ones, so the page shows progress instead of a list that
 * silently shrinks as the morning goes on.
 */
export function AttendanceOverviewPage() {
  const [date, setDate] = useState(today())

  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ['attendance', 'sections', date],
    queryFn: () => fetchSectionStatus(date),
  })

  const taken = data?.filter((s) => s.marked).length ?? 0
  const total = data?.length ?? 0

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Attendance"
        description="Which registers have been taken, and which are still outstanding."
        action={
          <Link to="/attendance/mark">
            <Button>Take attendance</Button>
          </Link>
        }
      />

      <Card className="mb-6">
        <CardBody>
          <div className="space-y-1.5 sm:max-w-xs">
            <label htmlFor="date" className="block text-sm font-medium text-ink-700">
              Date
            </label>
            <input
              id="date"
              type="date"
              className={fieldStyles}
              value={date}
              max={today()}
              onChange={(e) => setDate(e.target.value)}
            />
          </div>
        </CardBody>
      </Card>

      <Card>
        <CardHeader
          title="Registers"
          description={total > 0 ? `${taken} of ${total} taken` : undefined}
        />
        <CardBody className="p-0">
          {isPending && <TableSkeleton rows={5} columns={3} />}

          {isError && (
            <ErrorState
              message={error instanceof ApiError ? error.message : 'An unexpected error occurred.'}
              onRetry={() => void refetch()}
            />
          )}

          {data && data.length === 0 && (
            <EmptyState
              icon={<ClipboardList className="size-6" aria-hidden="true" />}
              title="No sections yet"
              description="Create classes and sections before taking attendance."
              action={
                <Link to="/academics/classes">
                  <Button>Go to classes</Button>
                </Link>
              }
            />
          )}

          {data && data.length > 0 && (
            <ul className="divide-y divide-ink-200">
              {data.map((section) => (
                <li
                  key={section.sectionId}
                  className="flex flex-wrap items-center gap-3 px-5 py-4"
                >
                  {section.marked ? (
                    <CheckCircle2
                      className="size-5 shrink-0 text-success-600"
                      aria-hidden="true"
                    />
                  ) : (
                    <Circle className="size-5 shrink-0 text-ink-300" aria-hidden="true" />
                  )}

                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2">
                      <p className="truncate text-sm font-medium text-ink-900">
                        {section.sectionName}
                      </p>
                      {section.marked ? (
                        <Badge tone="success">Taken</Badge>
                      ) : (
                        <Badge tone="warning">Not taken</Badge>
                      )}
                    </div>
                    <p className="mt-0.5 text-xs text-ink-500">
                      {section.enrolledStudents} enrolled
                      {section.marked ? ` · ${section.markedCount} marked` : ''}
                      {section.classTeacherName ? ` · ${section.classTeacherName}` : ''}
                    </p>
                  </div>

                  <div className="flex gap-2">
                    {section.enrolledStudents === 0 && !section.marked ? (
                      <span className="text-xs text-ink-500">No students yet</span>
                    ) : (
                      <Link to={`/attendance/mark?sectionId=${section.sectionId}&date=${date}`}>
                        <Button variant={section.marked ? 'secondary' : 'primary'} size="sm">
                          {section.marked ? 'Edit' : 'Take'}
                        </Button>
                      </Link>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}
