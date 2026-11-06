import { useQuery } from '@tanstack/react-query'
import { BookOpenCheck } from 'lucide-react'
import { fetchHomework, homeworkFilePath, scopeKey } from '@/api/endpoints/portal'
import { openHomeworkFile } from '@/api/endpoints/homework'
import { EmptyState } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { HomeworkItem } from '@/features/homework/HomeworkItem'
import { splitByDue } from '@/features/homework/dueDays'
import { localToday } from '@/lib/dates'
import { PortalQuery } from './PortalQuery'
import { usePortalScope } from './usePortalScope'

/**
 * Homework for the child's own section (owner, 2026-11-06), soonest due first; homework whose day has
 * passed is folded away below. Read only: nothing to hand in or tick off.
 */
export function PortalHomeworkPage() {
  const scope = usePortalScope()
  const toast = useToast()
  const today = localToday()
  const query = useQuery({ queryKey: [...scopeKey(scope), 'homework'], queryFn: () => fetchHomework(scope) })

  return (
    <PortalQuery
      query={query}
      subject="homework for this class"
      isEmpty={(items) => items.length === 0}
      empty={
        <EmptyState
          title="No homework yet"
          description="Homework the teachers set for this class will appear here."
          icon={<BookOpenCheck className="size-6" aria-hidden="true" />}
        />
      }
    >
      {(items) => {
        const { coming, earlier } = splitByDue(items, today)
        const open = (fileId: string, name: string) =>
          openHomeworkFile(homeworkFilePath(scope, fileId), name).catch(() => toast.error('The attachment could not be opened.'))
        return (
          <div className="space-y-3">
            {coming.length === 0 && <p className="text-sm text-ink-500">Nothing due from today on.</p>}
            {coming.map((item) => (
              <HomeworkItem key={item.id} item={item} today={today} showSections={false} onOpenFile={(f) => void open(f.id, f.fileName)} />
            ))}
            {earlier.length > 0 && (
              <details className="rounded-xl border border-ink-200 bg-ink-50/50">
                <summary className="cursor-pointer px-4 py-3 text-sm font-medium text-ink-700">
                  Earlier homework ({earlier.length})
                </summary>
                <div className="space-y-3 px-3 pb-3">
                  {earlier.map((item) => (
                    <HomeworkItem key={item.id} item={item} today={today} showSections={false} onOpenFile={(f) => void open(f.id, f.fileName)} />
                  ))}
                </div>
              </details>
            )}
          </div>
        )
      }}
    </PortalQuery>
  )
}
