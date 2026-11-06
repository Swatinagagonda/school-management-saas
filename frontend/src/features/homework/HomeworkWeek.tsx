import { ChevronLeft, ChevronRight } from 'lucide-react'
import { useMemo, useState } from 'react'
import type { Homework, HomeworkFileRef } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { cn } from '@/lib/cn'
import { dayMonth } from '@/lib/dates'
import { HomeworkItem } from './HomeworkItem'

function iso(date: Date): string {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

/** Monday of the week `offset` weeks from the one holding `today`. */
function mondayOf(today: string, offset: number): Date {
  const d = new Date(`${today}T00:00:00`)
  d.setDate(d.getDate() - ((d.getDay() + 6) % 7) + offset * 7)
  return d
}

/**
 * The class teacher's week (owner, 2026-11-06): days across, subjects down, each box the number of homework
 * due that day for that subject. A box opens its homework below. Monday to Saturday; Sunday only when
 * something is due on it.
 */
export function HomeworkWeek({
  items,
  today,
  onOpenFile,
}: {
  items: Homework[]
  today: string
  onOpenFile: (file: HomeworkFileRef) => void
}) {
  const [offset, setOffset] = useState(0)
  const [chosen, setChosen] = useState<{ day: string; subject: string } | null>(null)

  const monday = mondayOf(today, offset)
  const allDays = Array.from({ length: 7 }, (_, i) => {
    const d = new Date(monday)
    d.setDate(monday.getDate() + i)
    return d
  })
  const weekItems = items.filter((h) => h.dueOn >= iso(allDays[0]!) && h.dueOn <= iso(allDays[6]!))
  const days = allDays.filter((d, i) => i < 6 || weekItems.some((h) => h.dueOn === iso(d)))
  const subjects = useMemo(() => [...new Set(items.map((h) => h.subjectName))].sort(), [items])
  const inBox = (day: string, subject: string) => weekItems.filter((h) => h.dueOn === day && h.subjectName === subject)
  const shown = chosen ? inBox(chosen.day, chosen.subject) : []

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between gap-2">
        <Button size="sm" variant="secondary" aria-label="Previous week" onClick={() => { setOffset(offset - 1); setChosen(null) }}>
          <ChevronLeft className="size-4" aria-hidden="true" />
        </Button>
        <p className="text-sm font-medium text-ink-800">
          Week of {dayMonth(monday, { year: true })}
          {offset === 0 && <span className="font-normal text-ink-500"> · this week</span>}
        </p>
        <Button size="sm" variant="secondary" aria-label="Next week" onClick={() => { setOffset(offset + 1); setChosen(null) }}>
          <ChevronRight className="size-4" aria-hidden="true" />
        </Button>
      </div>

      {subjects.length === 0 ? (
        <p className="rounded-xl border border-dashed border-ink-200 p-4 text-sm text-ink-500">No homework set for your class yet.</p>
      ) : (
        <div className="overflow-x-auto rounded-xl border border-ink-200 bg-white">
          <table className="w-full min-w-[480px] border-collapse text-sm">
            <caption className="sr-only">Homework due each day this week, by subject</caption>
            <thead>
              <tr className="bg-ink-50 text-xs text-ink-600">
                <th scope="col" className="sticky left-0 bg-ink-50 px-3 py-2 text-left font-medium">Subject</th>
                {days.map((d) => (
                  <th key={iso(d)} scope="col" className={cn('px-2 py-2 text-center font-medium', iso(d) === today && 'text-brand-700')}>
                    {dayMonth(d, { weekday: true }).replace(',', '')}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {subjects.map((subject) => (
                <tr key={subject} className="border-t border-ink-100">
                  <th scope="row" className="sticky left-0 bg-white px-3 py-2 text-left font-medium text-ink-800">{subject}</th>
                  {days.map((d) => {
                    const day = iso(d)
                    const count = inBox(day, subject).length
                    const active = chosen?.day === day && chosen.subject === subject
                    return (
                      <td key={day} className="px-1 py-1 text-center">
                        {count > 0 ? (
                          <button
                            type="button"
                            onClick={() => setChosen(active ? null : { day, subject })}
                            aria-pressed={active}
                            aria-label={`${subject}, ${dayMonth(d, { weekday: true })}: ${count} homework`}
                            className={cn(
                              'min-h-9 w-full rounded-lg font-semibold tabular-nums',
                              active ? 'bg-brand-600 text-white' : 'bg-brand-50 text-brand-700 hover:bg-brand-100',
                            )}
                          >
                            {count}
                          </button>
                        ) : (
                          <span className="text-ink-300" aria-label="None">·</span>
                        )}
                      </td>
                    )
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {shown.length > 0 && (
        <div className="space-y-3">
          {shown.map((item) => (
            <HomeworkItem key={item.id} item={item} today={today} onOpenFile={onOpenFile} />
          ))}
        </div>
      )}
    </div>
  )
}
