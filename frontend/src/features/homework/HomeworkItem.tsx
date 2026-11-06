import { FileText, Image as ImageIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import type { Homework, HomeworkFileRef } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { showSize } from './attachments'
import { dueLabel } from './dueDays'

/**
 * One homework: subject, the day it is due, the text as the teacher wrote it, and its attachments.
 * Staff see who posted it and for which sections; families see the same card without the buttons.
 */
export function HomeworkItem({
  item,
  today,
  onOpenFile,
  showSections = true,
  actions,
}: {
  item: Homework
  today: string
  onOpenFile: (file: HomeworkFileRef) => void
  showSections?: boolean
  actions?: ReactNode
}) {
  const overdue = item.dueOn < today
  return (
    <article className="rounded-xl border border-ink-200 bg-white p-4" aria-label={`${item.subjectName} homework`}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="text-[15px] font-semibold text-ink-900">{item.subjectName}</h3>
        <Badge tone={overdue ? 'neutral' : item.dueOn === today ? 'warning' : 'info'}>{dueLabel(item.dueOn, today)}</Badge>
      </div>
      <p className="mt-0.5 text-sm text-ink-500">
        {showSections ? `${item.sections.map((s) => s.name).join(', ')} · ` : ''}
        {item.postedBy}
        {showSections && item.sentNowAt && <span className="text-success-700"> · Sent to families now</span>}
      </p>
      <p className="mt-3 text-sm whitespace-pre-wrap break-words text-ink-800">{item.body}</p>
      {item.files.length > 0 && (
        <ul className="mt-3 flex flex-wrap gap-2" aria-label="Attachments">
          {item.files.map((file) => (
            <li key={file.id} className="max-w-full">
              <button
                type="button"
                onClick={() => onOpenFile(file)}
                className="flex min-h-10 max-w-full items-center gap-2 rounded-lg border border-ink-200 bg-ink-50 px-3 py-2 text-left text-sm text-ink-700 hover:border-ink-300 hover:bg-white"
              >
                {file.contentType === 'application/pdf' ? (
                  <FileText className="size-4 shrink-0 text-ink-500" aria-hidden="true" />
                ) : (
                  <ImageIcon className="size-4 shrink-0 text-ink-500" aria-hidden="true" />
                )}
                <span className="truncate">{file.fileName}</span>
                <span className="shrink-0 text-xs text-ink-500">{showSize(file.sizeBytes)}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {actions && <div className="mt-3 flex flex-wrap gap-2 border-t border-ink-100 pt-3">{actions}</div>}
    </article>
  )
}
