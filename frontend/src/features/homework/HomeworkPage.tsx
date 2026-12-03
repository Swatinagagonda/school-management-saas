import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus, Sparkles } from 'lucide-react'
import { useEffect, useState, type ReactNode } from 'react'
import { useSearchParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import {
  deleteHomework,
  fetchHomeworkLists,
  fetchNextSchoolDay,
  openHomeworkFile,
  repeatHomework,
  staffHomeworkFilePath,
} from '@/api/endpoints/homework'
import type { Homework, HomeworkFileRef } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Modal } from '@/components/ui/Modal'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { localToday } from '@/lib/dates'
import { TeacherDraftDialog, type HomeworkPrefill } from '@/features/ai/TeacherDraftDialog'
import { useAiStatus } from '@/features/ai/useAiStatus'
import { HomeworkFormDialog } from './HomeworkFormDialog'
import { HomeworkItem } from './HomeworkItem'
import { HomeworkWeek } from './HomeworkWeek'
import { splitByDue } from './dueDays'

function message(error: unknown, fallback: string): string {
  return error instanceof ApiError || error instanceof Error ? error.message : fallback
}

/**
 * Homework, for teachers (owner, 2026-11-06). A teacher posts for their own class and subject, to several
 * sections at once, and may change, post again or delete what they posted. A class teacher also sees
 * every homework set for their class. The admin and principal have no homework. No grading, no handing in.
 */
export function HomeworkPage() {
  const { can } = useAuth()
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const today = localToday()
  const canPost = can('homework:post')

  const [editing, setEditing] = useState<Homework | null>(null)
  const [repeating, setRepeating] = useState<Homework | null>(null)
  const [problem, setProblem] = useState<string | null>(null)
  const [params, setParams] = useSearchParams()
  // The dashboard's Post homework button opens the form here.
  const [formOpen, setFormOpen] = useState(() => params.get('post') === '1' && canPost)
  // Draft with AI (owner, 2026-11-28): shown only when the school has AI on for staff.
  const aiStatus = useAiStatus(canPost)
  const canDraft = canPost && Boolean(aiStatus.data?.staffOn)
  const [draftOpen, setDraftOpen] = useState(false)
  const [prefill, setPrefill] = useState<HomeworkPrefill | null>(null)
  const [classView, setClassView] = useState<'list' | 'week'>(params.get('view') === 'week' ? 'week' : 'list')

  // Then the address is tidied, so a reload does not open it again.
  useEffect(() => {
    if (params.get('post') === '1') setParams({}, { replace: true })
  }, [params, setParams])

  const query = useQuery({ queryKey: ['homework', 'lists'], queryFn: fetchHomeworkLists })
  const refresh = () => void queryClient.invalidateQueries({ queryKey: ['homework', 'lists'] })

  const remove = useMutation({
    mutationFn: (item: Homework) => deleteHomework(item.id),
    onSuccess: () => {
      toast.success('Homework deleted')
      refresh()
    },
    onError: (e) => toast.error(message(e, 'The homework could not be deleted.')),
  })

  async function askDelete(item: Homework) {
    const ok = await confirm({
      title: `Delete this ${item.subjectName} homework?`,
      description: 'Families will no longer see it. Its attachments are deleted too.',
      confirmLabel: 'Delete homework',
      tone: 'danger',
    })
    if (ok) remove.mutate(item)
  }

  function openFile(file: HomeworkFileRef) {
    openHomeworkFile(staffHomeworkFilePath(file.id), file.fileName).catch((e: unknown) =>
      toast.error(message(e, 'The attachment could not be opened.')),
    )
  }

  function actions(item: Homework) {
    if (!item.mine) return undefined
    return (
      <>
        <Button size="sm" variant="secondary" onClick={() => { setEditing(item); setPrefill(null); setFormOpen(true) }}>
          Change
        </Button>
        <Button size="sm" variant="secondary" onClick={() => setRepeating(item)}>
          Post again
        </Button>
        <Button size="sm" variant="dangerGhost" onClick={() => void askDelete(item)}>
          Delete
        </Button>
      </>
    )
  }

  const lists = query.data

  return (
    <PageContainer>
      <PageHeader
        title="Homework"
        description="What each class has to do at home. Families see it in their portal."
        action={
          canPost && (
            <div className="flex w-full flex-col gap-2 sm:w-auto sm:flex-row">
              {canDraft && (
                <Button size="lg" variant="secondary" className="w-full sm:w-auto" leftIcon={<Sparkles className="size-5" aria-hidden="true" />} onClick={() => setDraftOpen(true)}>
                  Draft with AI
                </Button>
              )}
              <Button size="lg" className="w-full sm:w-auto" leftIcon={<Plus className="size-5" aria-hidden="true" />} onClick={() => { setEditing(null); setPrefill(null); setFormOpen(true) }}>
                Post homework
              </Button>
            </div>
          )
        }
      />

      {problem && (
        <Alert tone="warning" className="mb-4">
          {problem}
        </Alert>
      )}

      {query.isPending ? (
        <TableSkeleton rows={3} columns={2} />
      ) : query.isError ? (
        <ErrorState message={message(query.error, 'The homework could not be loaded.')} onRetry={() => void query.refetch()} />
      ) : (
        lists && (
          <div className="space-y-8">
            {canPost && (
              <HomeworkGroup
                title="Posted by me"
                items={lists.mine}
                today={today}
                onOpenFile={openFile}
                actions={actions}
                empty="Nothing posted yet. Use Post homework to set the first."
              />
            )}
            {lists.myClassSections.length > 0 && (
              <div>
                <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
                  <h2 className="text-base font-semibold text-ink-900">My class: {lists.myClassSections.join(', ')}</h2>
                  <div role="group" aria-label="Show my class as" className="flex rounded-lg bg-ink-100 p-1 text-sm">
                    {(['list', 'week'] as const).map((v) => (
                      <button
                        key={v}
                        type="button"
                        aria-pressed={classView === v}
                        onClick={() => setClassView(v)}
                        className={`min-h-8 rounded-md px-3 font-medium ${classView === v ? 'bg-white text-ink-900 shadow-xs' : 'text-ink-600'}`}
                      >
                        {v === 'list' ? 'List' : 'Week'}
                      </button>
                    ))}
                  </div>
                </div>
                {classView === 'week' ? (
                  <HomeworkWeek items={lists.myClass} today={today} onOpenFile={openFile} />
                ) : (
                  <HomeworkGroup
                    title={`My class: ${lists.myClassSections.join(', ')}`}
                    hideTitle
                    items={lists.myClass}
                    today={today}
                    onOpenFile={openFile}
                    actions={actions}
                    empty="No homework set for your class yet."
                  />
                )}
              </div>
            )}
            {!canPost && lists.myClassSections.length === 0 && (
              <EmptyState title="No homework to show" description="Homework appears here for the classes you teach." />
            )}
          </div>
        )
      )}

      {canDraft && (
        <TeacherDraftDialog
          open={draftOpen}
          simulated={aiStatus.data?.simulated ?? true}
          onClose={() => setDraftOpen(false)}
          onUseAsHomework={(filled) => {
            setDraftOpen(false)
            setEditing(null)
            setPrefill(filled)
            setFormOpen(true)
          }}
        />
      )}
      <HomeworkFormDialog
        open={formOpen}
        editing={editing}
        prefill={prefill}
        onClose={() => setFormOpen(false)}
        onSaved={(note) => {
          setFormOpen(false)
          setProblem(note)
          toast.success(editing ? 'Homework changed' : 'Homework posted')
          refresh()
        }}
      />
      <RepeatDialog
        item={repeating}
        onClose={() => setRepeating(null)}
        onDone={() => {
          setRepeating(null)
          toast.success('Homework posted again')
          refresh()
        }}
      />
    </PageContainer>
  )
}

function HomeworkGroup({
  title,
  hideTitle = false,
  items,
  today,
  onOpenFile,
  actions,
  empty,
}: {
  title: string
  /** The heading is drawn outside, with the List and Week buttons. */
  hideTitle?: boolean
  items: Homework[]
  today: string
  onOpenFile: (file: HomeworkFileRef) => void
  actions: (item: Homework) => ReactNode
  empty: string
}) {
  const { coming, earlier } = splitByDue(items, today)
  return (
    <section aria-label={title}>
      {!hideTitle && <h2 className="mb-3 text-base font-semibold text-ink-900">{title}</h2>}
      {items.length === 0 ? (
        <p className="rounded-xl border border-dashed border-ink-200 p-4 text-sm text-ink-500">{empty}</p>
      ) : (
        <div className="space-y-3">
          {coming.length === 0 && <p className="text-sm text-ink-500">Nothing due from today on.</p>}
          {coming.map((item) => (
            <HomeworkItem key={item.id} item={item} today={today} onOpenFile={onOpenFile} actions={actions(item)} />
          ))}
          {earlier.length > 0 && (
            <details className="group rounded-xl border border-ink-200 bg-ink-50/50">
              <summary className="cursor-pointer px-4 py-3 text-sm font-medium text-ink-700">
                Earlier homework ({earlier.length})
              </summary>
              <div className="space-y-3 px-3 pb-3">
                {earlier.map((item) => (
                  <HomeworkItem key={item.id} item={item} today={today} onOpenFile={onOpenFile} actions={actions(item)} />
                ))}
              </div>
            </details>
          )}
        </div>
      )}
    </section>
  )
}

/** Post the same homework, with its sections and attachments, for a new day. */
function RepeatDialog({ item, onClose, onDone }: { item: Homework | null; onClose: () => void; onDone: () => void }) {
  const nextDay = useQuery({
    queryKey: ['homework', 'next-school-day', localToday()],
    queryFn: () => fetchNextSchoolDay(),
    enabled: !!item,
  })
  const [chosen, setChosen] = useState<string | null>(null)
  const dueOn = chosen ?? nextDay.data ?? ''
  const repeat = useMutation({
    mutationFn: () => repeatHomework(item!.id, dueOn),
    onSuccess: () => {
      setChosen(null)
      onDone()
    },
  })

  return (
    <Modal
      open={!!item}
      onClose={() => {
        setChosen(null)
        repeat.reset()
        onClose()
      }}
      title="Post again"
      description={item ? `${item.subjectName} · ${item.sections.map((s) => s.name).join(', ')}` : undefined}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={repeat.isPending}>
            Cancel
          </Button>
          <Button onClick={() => repeat.mutate()} disabled={!dueOn} isLoading={repeat.isPending}>
            Post again
          </Button>
        </>
      }
    >
      <div className="space-y-3">
        {repeat.isError && <Alert tone="danger">{message(repeat.error, 'It could not be posted again.')}</Alert>}
        <p className="text-sm text-ink-600">The same text, sections and attachments, as a new homework.</p>
        <div className="text-sm">
          <label className="block">
            <span className="mb-1 block font-medium text-ink-800">Due on</span>
            <span className="block w-48">
              <input type="date" className={fieldStyles} value={dueOn} min={localToday()} onChange={(e) => setChosen(e.target.value)} />
            </span>
          </label>
          {chosen === null && nextDay.data && (
            <span className="mt-1 block text-xs text-ink-500">The next school day, filled in for you. You can change it.</span>
          )}
        </div>
      </div>
    </Modal>
  )
}

