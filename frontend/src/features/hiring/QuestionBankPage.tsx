import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Pencil, Plus, Trash2 } from 'lucide-react'
import { useId, useState } from 'react'
import { deleteQuestion, fetchQuestionPosts, fetchQuestions, type Question } from '@/api/endpoints/hiring'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { conflictOr, QUESTION_CONFLICT } from './hiringShared'
import { QuestionDialog } from './QuestionDialog'
import { QuestionPapersCard } from './QuestionPapers'

const NEW_POST = '__new__'

/**
 * Staff › Hiring › Question bank (owner, 2026-12-16, step Q1): the school's own interview questions, per post, with
 * marks and an optional answer key; added, changed and removed one by one. At most 300 a post.
 */
export function QuestionBankPage() {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const ids = { post: useId(), newPost: useId() }
  const [choice, setChoice] = useState('')
  const [typed, setTyped] = useState('')
  const [dialog, setDialog] = useState<{ editing?: Question } | null>(null)
  const [error, setError] = useState<string | null>(null)

  const posts = useQuery({ queryKey: ['hiring', 'question-posts'], queryFn: fetchQuestionPosts })
  const post = (choice === NEW_POST ? typed : choice).trim().replace(/\s+/g, ' ')
  const list = useQuery({ queryKey: ['hiring', 'questions', post.toLowerCase()], queryFn: () => fetchQuestions(post), enabled: post !== '' })
  const rows = list.data ?? []
  const total = rows.reduce((sum, q) => sum + Number(q.marks), 0)

  const refresh = () => { void queryClient.invalidateQueries({ queryKey: ['hiring'] }) }
  const remove = useMutation({
    mutationFn: (q: Question) => deleteQuestion(q.id, q.version),
    onSuccess: refresh,
    onError: (err) => setError(conflictOr(err, 'The question could not be removed.', QUESTION_CONFLICT)),
  })

  return (
    <PageContainer>
      <PageHeader title="Question bank" description="Your own interview questions for each post, with marks and an answer key for interviewers."
        action={post && (
          <Button leftIcon={<Plus className="size-4" aria-hidden="true" />} onClick={() => { setError(null); setDialog({}) }}>Add question</Button>
        )} />

      <div className="mb-4 flex flex-wrap items-end gap-3">
        <label htmlFor={ids.post} className="block w-full max-w-xs text-sm font-medium text-ink-800">Post
          <select id={ids.post} value={choice} onChange={(e) => { setChoice(e.target.value); setError(null) }} className={cn(fieldStyles, 'mt-1')}>
            <option value="">Choose a post</option>
            {(posts.data ?? []).map((p) => (
              <option key={p.post} value={p.post}>{p.post} ({p.questions})</option>
            ))}
            <option value={NEW_POST}>Another post…</option>
          </select>
        </label>
        {choice === NEW_POST && (
          <label htmlFor={ids.newPost} className="block w-full max-w-xs text-sm font-medium text-ink-800">Name of the post
            <input id={ids.newPost} value={typed} maxLength={100} placeholder="Mathematics teacher"
              onChange={(e) => setTyped(e.target.value)} className={cn(fieldStyles, 'mt-1')} />
          </label>
        )}
      </div>

      {error && <div className="mb-4"><Alert tone="danger">{error}</Alert></div>}

      {post && <QuestionPapersCard post={post} />}

      <Card>
        {!post ? (
          <EmptyState title="No post chosen" description="Pick a post to see its questions, or choose Another post to start a new one." />
        ) : list.isLoading ? (
          <TableSkeleton rows={4} />
        ) : list.isError ? (
          <ErrorState title="The questions could not be loaded" message="Check your connection and try again." onRetry={() => void list.refetch()} />
        ) : rows.length === 0 ? (
          <EmptyState title={`No questions for ${post} yet`} description="Add the first one with Add question." />
        ) : (
          <>
            <p className="px-4 pt-3 text-sm text-ink-600">
              {rows.length} {rows.length === 1 ? 'question' : 'questions'}, {total} marks in all. At most 300 a post.
            </p>
            <Table>
              <THead>
                <Th className="w-12">No.</Th>
                <Th>Question</Th>
                <Th className="w-20">Marks</Th>
                <Th>Answer key</Th>
                <Th className="w-40"><span className="sr-only">Actions</span></Th>
              </THead>
              <TBody>
                {rows.map((q, i) => (
                  <Tr key={q.id}>
                    <Td className="align-top">{i + 1}</Td>
                    <Td className="whitespace-pre-wrap align-top">{q.question}</Td>
                    <Td className="align-top">{Number(q.marks)}</Td>
                    <Td className="whitespace-pre-wrap align-top text-ink-600">{q.answerKey || '—'}</Td>
                    <Td className="align-top">
                      <div className="flex justify-end gap-1">
                        <Button size="sm" variant="ghost" aria-label={`Change question ${i + 1}`}
                          leftIcon={<Pencil className="size-4" aria-hidden="true" />}
                          onClick={() => { setError(null); setDialog({ editing: q }) }}>Change</Button>
                        <Button size="sm" variant="dangerGhost" aria-label={`Remove question ${i + 1}`}
                          leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                          onClick={async () => {
                            setError(null)
                            if (await confirm({
                              title: `Remove question ${i + 1}?`,
                              description: 'It is removed from the question bank. This cannot be undone.',
                              confirmLabel: 'Remove question',
                              tone: 'danger',
                            })) remove.mutate(q)
                          }}>Remove</Button>
                      </div>
                    </Td>
                  </Tr>
                ))}
              </TBody>
            </Table>
          </>
        )}
      </Card>

      {dialog && (
        <QuestionDialog post={post} editing={dialog.editing} onClose={() => setDialog(null)}
          onSaved={() => {
            setDialog(null)
            refresh()
            if (choice === NEW_POST) { setChoice(post); setTyped('') }
          }} />
      )}
    </PageContainer>
  )
}
