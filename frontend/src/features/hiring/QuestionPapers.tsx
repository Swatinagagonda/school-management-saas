import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Download, FileText, Printer, Trash2, Upload } from 'lucide-react'
import { useId, useState } from 'react'
import {
  deleteQuestionPaper, fetchQuestionPaperFile, fetchQuestionPapers, PAPER_ACCEPT, PAPER_MAX_BYTES, uploadQuestionPaper,
  type QuestionPaper,
} from '@/api/endpoints/hiring'
import { saveBlob } from '@/api/endpoints/reports'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Modal } from '@/components/ui/Modal'
import { Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { printPdf } from '@/lib/printPdf'
import { canPrint, conflictOr, fileSize, printImage } from './hiringShared'
import { Required } from './Required'

const PAPER_CONFLICT = 'Someone else changed this paper. Reload to see their changes.'

/**
 * Uploaded question papers for one post (owner, 2026-12-17, V90): download, print (a PDF or a photo; a Word file is
 * downloaded to print from Word), and, on the question bank, upload and remove.
 */
function PaperList({ post, manage }: { post: string; manage: boolean }) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const [error, setError] = useState<string | null>(null)
  const list = useQuery({ queryKey: ['hiring', 'papers', post.toLowerCase()], queryFn: () => fetchQuestionPapers(post) })
  const open = useMutation({
    mutationFn: ({ paper }: { paper: QuestionPaper; print: boolean }) => fetchQuestionPaperFile(paper.id, paper.fileName, paper.contentType),
    onSuccess: (file, { print }) => {
      if (!print) saveBlob(file.blob, file.fileName)
      else if (file.contentType === 'application/pdf') printPdf(file.blob)
      else printImage(file.blob)
    },
    onError: (err) => setError(conflictOr(err, 'The paper could not be opened.', PAPER_CONFLICT)),
  })
  const remove = useMutation({
    mutationFn: (paper: QuestionPaper) => deleteQuestionPaper(paper.id, paper.version),
    onSuccess: () => { void queryClient.invalidateQueries({ queryKey: ['hiring', 'papers'] }) },
    onError: (err) => setError(conflictOr(err, 'The paper could not be removed.', PAPER_CONFLICT)),
  })

  if (list.isPending) return <Skeleton className="h-16 w-full" />
  if (list.isError) return <Alert tone="danger">The question papers could not be loaded.</Alert>
  return (
    <div className="space-y-2">
      {error && <Alert tone="danger">{error}</Alert>}
      {list.data.length === 0 ? (
        <p className="text-sm text-ink-600">No question papers for {post} yet.</p>
      ) : (
        <ul className="divide-y divide-ink-100" aria-label={`Question papers for ${post}`}>
          {list.data.map((p) => (
            <li key={p.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
              <div className="flex min-w-0 items-center gap-2">
                <FileText className="size-5 shrink-0 text-ink-400" aria-hidden="true" />
                <div className="min-w-0">
                  <p className="truncate text-sm font-medium text-ink-900">{p.title}</p>
                  <p className="truncate text-xs text-ink-500">{p.fileName} · {fileSize(p.size)}</p>
                </div>
              </div>
              <div className="flex gap-1">
                <Button size="sm" variant="ghost" aria-label={`Download ${p.title}`} leftIcon={<Download className="size-4" aria-hidden="true" />}
                  onClick={() => { setError(null); open.mutate({ paper: p, print: false }) }}>Download</Button>
                {canPrint(p.contentType) && (
                  <Button size="sm" variant="ghost" aria-label={`Print ${p.title}`} leftIcon={<Printer className="size-4" aria-hidden="true" />}
                    onClick={() => { setError(null); open.mutate({ paper: p, print: true }) }}>Print</Button>
                )}
                {manage && (
                  <Button size="sm" variant="dangerGhost" aria-label={`Remove ${p.title}`} leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                    onClick={async () => {
                      setError(null)
                      if (await confirm({
                        title: `Remove ${p.title}?`,
                        description: 'The paper and its file are deleted. This cannot be undone.',
                        confirmLabel: 'Remove paper',
                        tone: 'danger',
                      })) remove.mutate(p)
                    }}>Remove</Button>
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

/** On the question bank: the post's papers, with upload. */
export function QuestionPapersCard({ post }: { post: string }) {
  const [uploading, setUploading] = useState(false)
  return (
    <Card className="mb-4">
      <CardHeader title="Question papers" description="Ready papers you upload for this post: a PDF, Word (.docx), or a JPG/PNG photo, up to 10 MB."
        action={<Button size="sm" leftIcon={<Upload className="size-4" aria-hidden="true" />} onClick={() => setUploading(true)}>Upload paper</Button>} />
      <CardBody>
        <PaperList post={post} manage />
      </CardBody>
      {uploading && <UploadPaperDialog post={post} onClose={() => setUploading(false)} />}
    </Card>
  )
}

function UploadPaperDialog({ post, onClose }: { post: string; onClose: () => void }) {
  const queryClient = useQueryClient()
  const ids = { title: useId(), file: useId() }
  const [title, setTitle] = useState('')
  const [file, setFile] = useState<File | null>(null)
  const [fileError, setFileError] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const upload = useMutation({
    mutationFn: () => uploadQuestionPaper(post, title.trim(), file!),
    onSuccess: () => { void queryClient.invalidateQueries({ queryKey: ['hiring', 'papers'] }); onClose() },
    onError: (err) => setError(conflictOr(err, 'The paper could not be uploaded.', PAPER_CONFLICT)),
  })
  const pick = (f: File | null) => {
    setFileError(null)
    setFile(null)
    if (!f) return
    if (!/\.(pdf|docx|jpe?g|png)$/i.test(f.name)) { setFileError('Choose a PDF, a Word file (.docx), or a JPG or PNG photo.'); return }
    if (f.size > PAPER_MAX_BYTES) { setFileError('A question paper can be at most 10 MB.'); return }
    setFile(f)
  }
  return (
    <Modal open onClose={onClose} size="md" title="Upload a question paper" description={`For ${post}.`}
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button disabled={!title.trim() || !file} isLoading={upload.isPending} onClick={() => { setError(null); upload.mutate() }}>Upload</Button>
        </>
      )}>
      <div className="space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        <label htmlFor={ids.title} className="block text-sm font-medium text-ink-800">Title<Required />
          <input id={ids.title} aria-required="true" value={title} maxLength={120} placeholder="Written test, Set A"
            onChange={(e) => setTitle(e.target.value)} className={cn(fieldStyles, 'mt-1')} />
        </label>
        <label htmlFor={ids.file} className="block text-sm font-medium text-ink-800">File<Required />
          <input id={ids.file} aria-required="true" type="file" accept={PAPER_ACCEPT} onChange={(e) => pick(e.target.files?.[0] ?? null)}
            className="mt-1 block w-full text-sm text-ink-700 file:mr-3 file:rounded-lg file:border-0 file:bg-ink-100 file:px-3 file:py-2 file:text-sm file:font-medium file:text-ink-800 hover:file:bg-ink-200" />
        </label>
        <p className="text-xs text-ink-500">A PDF, Word (.docx), or a JPG/PNG photo of the paper, up to 10 MB.</p>
        {fileError && <p className="text-xs text-danger-600">{fileError}</p>}
      </div>
    </Modal>
  )
}

/** On a candidate's page: the papers for the post they applied for, to download or print. */
export function PapersForPostDialog({ post, onClose }: { post: string; onClose: () => void }) {
  return (
    <Modal open onClose={onClose} size="md" title="Question papers" description={`For ${post}. Upload papers in Hiring, Question bank.`}
      footer={<Button variant="secondary" onClick={onClose}>Close</Button>}>
      <PaperList post={post} manage={false} />
    </Modal>
  )
}
