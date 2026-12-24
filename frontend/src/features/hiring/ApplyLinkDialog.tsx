import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Check, Copy, MessageCircle, Printer, RefreshCw } from 'lucide-react'
import { useId, useState } from 'react'
import { Link } from 'react-router-dom'
import { fetchApplyLink, renewApplyLink, saveApplyLink, type ApplyLinkSettings } from '@/api/endpoints/hiring'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Modal } from '@/components/ui/Modal'
import { Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { conflictOr } from './hiringShared'

const LINK_CONFLICT = 'Someone else changed the apply link. Close this and open it again.'

/**
 * The school's apply link (owner, 2026-12-16, step A2): open or close it, choose the posts open, and share it (copy,
 * WhatsApp, a printed poster with a QR code). A new link stops the old one at once.
 */
export function ApplyLinkDialog({ onClose }: { onClose: () => void }) {
  const settings = useQuery({ queryKey: ['hiring', 'apply-link'], queryFn: fetchApplyLink })
  return (
    <Modal open onClose={onClose} size="md" title="Apply link"
      description="One link for candidates to apply themselves. Each application appears here as Applied."
      footer={<Button variant="secondary" onClick={onClose}>Close</Button>}>
      {settings.isPending ? <Skeleton className="h-48 w-full" />
        : settings.isError ? <Alert tone="danger">The apply link could not be loaded.</Alert>
          : <LinkForm start={settings.data} />}
    </Modal>
  )
}

function LinkForm({ start }: { start: ApplyLinkSettings }) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const ids = { enabled: useId(), posts: useId() }
  const [current, setCurrent] = useState(start)
  const [enabled, setEnabled] = useState(start.enabled)
  const [posts, setPosts] = useState(start.openPosts.join('\n'))
  const [error, setError] = useState<string | null>(null)
  const [saved, setSaved] = useState(false)
  const [copied, setCopied] = useState(false)
  const list = posts.split('\n').map((p) => p.trim()).filter(Boolean)
  const known = current.version >= 0

  const fresh = (next: ApplyLinkSettings) => {
    setCurrent(next)
    queryClient.setQueryData(['hiring', 'apply-link'], next)
  }
  const save = useMutation({
    mutationFn: () => saveApplyLink({ enabled, openPosts: list, version: known ? current.version : undefined }),
    onSuccess: (next) => { fresh(next); setSaved(true) },
    onError: (err) => setError(conflictOr(err, 'The apply link could not be saved.', LINK_CONFLICT)),
  })
  const renew = useMutation({
    mutationFn: () => renewApplyLink(current.version),
    onSuccess: (next) => { fresh(next); setCopied(false) },
    onError: (err) => setError(conflictOr(err, 'A new link could not be made.', LINK_CONFLICT)),
  })
  const link = current.link ?? null
  const shareText = link ? `We are hiring. Apply here: ${link}` : ''

  return (
    <div className="space-y-4">
      {error && <Alert tone="danger">{error}</Alert>}
      {saved && !error && <Alert tone="success">{current.enabled ? 'Saved. The link is open.' : 'Saved. The link is closed.'}</Alert>}
      <label htmlFor={ids.enabled} className="flex items-center gap-2 text-sm font-medium text-ink-800">
        <input id={ids.enabled} type="checkbox" checked={enabled} onChange={(e) => { setEnabled(e.target.checked); setSaved(false) }} className="size-4" />
        Open for applications
      </label>
      <label htmlFor={ids.posts} className="block text-sm font-medium text-ink-800">Posts open now, one a line
        <textarea id={ids.posts} rows={4} value={posts} placeholder={'Mathematics teacher\nClerk'}
          onChange={(e) => { setPosts(e.target.value); setSaved(false) }} className={cn(fieldStyles, 'mt-1 h-auto py-2')} />
      </label>
      <p className="text-xs text-ink-500">Candidates choose one of these. At most 30 posts, each up to 60 characters.</p>
      <Button isLoading={save.isPending} disabled={enabled && list.length === 0}
        onClick={() => { setError(null); save.mutate() }}>
        Save
      </Button>

      {link && !current.enabled && (
        <Alert tone="warning">
          The link is closed, so candidates see "not open". Tick Open for applications, add the posts, and Save to share it.
        </Alert>
      )}
      {link && current.enabled && (
        <section aria-label="Share the link" className="space-y-2 border-t border-ink-100 pt-4">
          <p className="text-sm text-success-700">Open: candidates can apply for {current.openPosts.join(', ')}.</p>
          <p className="break-all rounded-lg bg-ink-50 px-3 py-2 font-mono text-xs text-ink-700">{link}</p>
          <div className="flex flex-wrap gap-2">
            <Button size="sm" variant="secondary"
              leftIcon={copied ? <Check className="size-4" aria-hidden="true" /> : <Copy className="size-4" aria-hidden="true" />}
              onClick={() => { void navigator.clipboard?.writeText(link).then(() => setCopied(true), () => setCopied(false)) }}>
              {copied ? 'Copied' : 'Copy link'}
            </Button>
            <a href={`https://wa.me/?text=${encodeURIComponent(shareText)}`} target="_blank" rel="noopener noreferrer"
              className="inline-flex items-center gap-2 rounded-lg bg-success-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-success-700">
              <MessageCircle className="size-4" aria-hidden="true" /> Share on WhatsApp
            </a>
            <Link to="/hiring/apply-poster"
              className="inline-flex items-center gap-2 rounded-lg border border-ink-200 px-3 py-1.5 text-sm font-medium text-ink-800 hover:bg-ink-50">
              <Printer className="size-4" aria-hidden="true" /> Poster with QR
            </Link>
            <Button size="sm" variant="dangerGhost" isLoading={renew.isPending} leftIcon={<RefreshCw className="size-4" aria-hidden="true" />}
              onClick={async () => {
                setError(null)
                if (await confirm({
                  title: 'Make a new link?',
                  description: 'The old link stops working at once, also on posters and messages already shared.',
                  confirmLabel: 'Make a new link',
                  tone: 'danger',
                })) renew.mutate()
              }}>
              Make a new link
            </Button>
          </div>
        </section>
      )}
    </div>
  )
}
