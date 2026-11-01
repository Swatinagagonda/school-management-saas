import { ArrowRight, ClipboardList, PencilLine } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import type { PaperToMark } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Card, CardHeader } from '@/components/ui/Card'
import { cn } from '@/lib/cn'
import { showDate } from '@/lib/dates'
import { marksLink } from './papersToMarkQuery'

const done = (paper: PaperToMark) => paper.total > 0 && paper.entered >= paper.total

/** Still to finish first, then the finished ones; each in date order as the server gave them. */
function ordered(papers: PaperToMark[]) {
  return [...papers.filter((p) => !done(p)), ...papers.filter(done)]
}

function PaperRow({ paper, current }: { paper: PaperToMark; current?: boolean }) {
  return (
    <li>
      <Link
        to={marksLink(paper)}
        aria-current={current ? 'true' : undefined}
        className={cn(
          'flex items-center gap-3 px-5 py-3 transition-colors hover:bg-brand-50/50',
          current && 'bg-brand-50/70',
        )}
      >
        <div className="min-w-0 flex-1">
          <p className="truncate text-sm font-medium text-ink-900">
            {paper.subjectName} · {paper.className} {paper.sectionName}
          </p>
          <p className="truncate text-xs text-ink-500">
            {paper.examName} · {showDate(paper.examDate)}
          </p>
        </div>
        {done(paper) ? (
          <Badge tone="success" withDot>All {paper.total} entered</Badge>
        ) : (
          <span className="shrink-0 text-xs font-medium text-ink-700 tabular-nums">
            {paper.entered} of {paper.total} entered
          </span>
        )}
        <ArrowRight className="size-4 shrink-0 text-ink-300" aria-hidden="true" />
      </Link>
    </li>
  )
}

/**
 * On the marks page: the teacher's own papers, one click each to open with exam, paper and section chosen
 * (owner, 2026-11-01). Shows the first few; the rest one click away.
 */
export function PapersToMarkCard({ papers, currentScheduleId, currentSectionId }: {
  papers: PaperToMark[]
  currentScheduleId?: string
  currentSectionId?: string
}) {
  const [all, setAll] = useState(false)
  const list = ordered(papers)
  const shown = all ? list : list.slice(0, 6)
  const left = list.filter((p) => !done(p)).length
  return (
    <Card className="mb-6" data-testid="papers-to-mark">
      <CardHeader
        icon={<ClipboardList className="size-[18px]" aria-hidden="true" />}
        title="Papers to mark"
        description={left === 0 ? 'Every paper you teach has its marks in.' : `${left} of yours still to finish`}
      />
      <ul className="divide-y divide-ink-100">
        {shown.map((paper) => (
          <PaperRow
            key={`${paper.scheduleId}-${paper.sectionId}`}
            paper={paper}
            current={paper.scheduleId === currentScheduleId && paper.sectionId === currentSectionId}
          />
        ))}
      </ul>
      {list.length > shown.length && (
        <button
          type="button"
          onClick={() => setAll(true)}
          className="w-full border-t border-ink-100 px-5 py-2.5 text-sm font-medium text-brand-700 hover:bg-brand-50/50"
        >
          Show all {list.length}
        </button>
      )}
    </Card>
  )
}

/**
 * On the teacher's dashboard: the papers still missing marks, each opening straight into marks entry.
 * Not shown when there is nothing left to mark.
 */
export function MarksToEnterCard({ papers }: { papers: PaperToMark[] }) {
  const open = papers.filter((p) => !done(p))
  if (open.length === 0) return null
  return (
    <Card data-testid="marks-to-enter">
      <CardHeader
        icon={<PencilLine className="size-[18px]" aria-hidden="true" />}
        title="Marks to enter"
        description={`${open.length} ${open.length === 1 ? 'paper' : 'papers'} still to finish`}
        action={
          <Link to="/exams/marks" className="inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:text-brand-800">
            All
            <ArrowRight className="size-3.5" aria-hidden="true" />
          </Link>
        }
      />
      <ul className="divide-y divide-ink-100">
        {open.slice(0, 5).map((paper) => (
          <PaperRow key={`${paper.scheduleId}-${paper.sectionId}`} paper={paper} />
        ))}
      </ul>
    </Card>
  )
}
