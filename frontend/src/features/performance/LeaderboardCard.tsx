import { useQuery } from '@tanstack/react-query'
import { Trophy } from 'lucide-react'
import { useId, useState } from 'react'
import { fetchLeaderboard } from '@/api/endpoints/performance'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'

/**
 * Step L1 (owner, 2026-12-17): the class leaderboard on the staff dashboard. The principal picks any class; a class
 * teacher sees only their own. Each class's top 10 in its latest published exam, ranked exactly as on the results page
 * (ties share a rank; a paper marked Absent means no position, never a zero). Never shown in the parent or student
 * portal.
 */
export function LeaderboardCard() {
  const id = useId()
  const boards = useQuery({ queryKey: ['performance', 'leaderboard'], queryFn: fetchLeaderboard })
  const [chosen, setChosen] = useState<string | null>(null)
  const list = boards.data ?? []
  if (list.length === 0) return null
  const board = list.find((b) => b.sectionId === chosen) ?? list.find((b) => b.top.length > 0) ?? list[0]!
  const label = (b: { className: string; sectionName: string }) => `${b.className} ${b.sectionName}`

  return (
    <Card>
      <CardHeader title="Class leaderboard" description="Top 10 in each class's latest published exam, as on the results page. Staff only."
        action={list.length > 1 ? (
          <label htmlFor={id} className="text-sm text-ink-700">
            <span className="sr-only">Class</span>
            <select id={id} value={board.sectionId} onChange={(e) => setChosen(e.target.value)} className={cn(fieldStyles, 'h-9 py-1')}>
              {list.map((b) => <option key={b.sectionId} value={b.sectionId}>{label(b)}</option>)}
            </select>
          </label>
        ) : undefined} />
      <CardBody>
        {!board.examName ? (
          <p className="text-sm text-ink-600">{label(board)} has no published exam this year yet.</p>
        ) : board.top.length === 0 ? (
          <p className="text-sm text-ink-600">No one in {label(board)} has a position in {board.examName} yet.</p>
        ) : (
          <>
            <p className="mb-2 text-sm text-ink-600">{label(board)} · {board.examName}</p>
            <ol className="divide-y divide-ink-100" aria-label={`Leaderboard, ${label(board)}, ${board.examName}`}>
              {board.top.map((e) => (
                <li key={e.studentId} className="flex items-center justify-between gap-3 py-2 text-sm">
                  <span className="flex min-w-0 items-center gap-3">
                    <span className={cn('flex size-7 shrink-0 items-center justify-center rounded-full text-xs font-semibold',
                      e.rank <= 3 ? 'bg-warning-50 text-warning-700 ring-1 ring-warning-100' : 'bg-ink-50 text-ink-600')}
                      aria-label={`Rank ${e.rank}`}>
                      {e.rank === 1 ? <Trophy className="size-4" aria-hidden="true" /> : e.rank}
                    </span>
                    <span className="truncate font-medium text-ink-900">{e.name}</span>
                  </span>
                  <span className="shrink-0 tabular-nums text-ink-700">{e.percentage}%</span>
                </li>
              ))}
            </ol>
          </>
        )}
        {board.notPlaced > 0 && (
          <p className="mt-2 text-xs text-ink-500">
            {board.notPlaced === 1 ? '1 student has' : `${board.notPlaced} students have`} no position yet: a paper is marked
            Absent (never counted as zero).
          </p>
        )}
      </CardBody>
    </Card>
  )
}
