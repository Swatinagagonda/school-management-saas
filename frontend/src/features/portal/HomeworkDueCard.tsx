import { useQuery } from '@tanstack/react-query'
import { ArrowRight, BookOpenCheck } from 'lucide-react'
import { Link } from 'react-router-dom'
import { fetchHomeworkDueNext } from '@/api/endpoints/portal'
import { dueLabel } from '@/features/homework/dueDays'
import { localToday } from '@/lib/dates'

/**
 * The portal home's "Due tomorrow" card (owner, 2026-11-06): homework due on the next school day, days off
 * and holidays skipped (so on a Friday it shows Monday's). One block per child, each opening their Homework
 * tab. Nothing is shown when nothing is due.
 */
export function HomeworkDueCard({ student }: { student: boolean }) {
  const query = useQuery({ queryKey: ['portal', 'homework', 'due-next'], queryFn: fetchHomeworkDueNext })
  const data = query.data
  if (!data || data.children.length === 0) return null
  const heading = dueLabel(data.dueOn, localToday())

  return (
    <section aria-label={heading} className="rounded-xl border border-ink-200/80 bg-white p-4 shadow-card sm:p-5">
      <div className="mb-3 flex items-center gap-3">
        <span className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-brand-600 ring-1 ring-brand-100">
          <BookOpenCheck className="size-5" aria-hidden="true" />
        </span>
        <h2 className="text-base font-semibold text-ink-900">Homework {heading.charAt(0).toLowerCase() + heading.slice(1)}</h2>
      </div>
      <ul className="divide-y divide-ink-100">
        {data.children.map((child) => (
          <li key={child.childId}>
            <Link
              to={student ? '/portal/me/homework' : `/portal/children/${child.childId}/homework`}
              className="group flex items-start gap-3 py-3 first:pt-0 last:pb-0"
            >
              <span className="min-w-0 flex-1">
                {!student && <span className="block text-sm font-medium text-ink-900">{child.childName}</span>}
                <ul className="mt-0.5 space-y-0.5">
                  {child.items.map((item, index) => (
                    <li key={index} className="truncate text-sm text-ink-600">
                      <span className="font-medium text-ink-800">{item.subjectName}:</span> {item.firstLine}
                    </li>
                  ))}
                </ul>
              </span>
              <span className="inline-flex shrink-0 items-center gap-1 text-sm font-medium text-brand-700">
                <span className="hidden sm:inline">Homework</span>
                <ArrowRight className="size-4 transition-transform group-hover:translate-x-0.5" aria-hidden="true" />
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  )
}
