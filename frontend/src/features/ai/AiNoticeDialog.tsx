import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Sparkles } from 'lucide-react'
import { useId, useState } from 'react'
import { ApiError } from '@/api/client'
import { draftNotice } from '@/api/endpoints/ai'
import type { AiLanguage, AiNoticeDraft, AiNoticeMode } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAiStatus } from './useAiStatus'

const LANGUAGES: { value: AiLanguage; label: string }[] = [
  { value: 'ENGLISH', label: 'English' },
  { value: 'KANNADA', label: 'ಕನ್ನಡ Kannada' },
  { value: 'HINDI', label: 'हिन्दी Hindi' },
]

/**
 * The "AI draft" button on the notice form, and its dialog (a bottom sheet
 * on a phone). Shown only when the school has the AI switched on. The AI's
 * answer is shown first; "Use this" puts it in the form, and the person
 * still saves and publishes it themselves.
 */
export function AiNoticeButton({ title, content, onUse }: {
  title: string
  content: string
  onUse: (draft: AiNoticeDraft) => void
}) {
  const status = useAiStatus()
  const [open, setOpen] = useState(false)
  if (!status.data?.enabled) return null
  return (
    <div className="flex justify-end">
      <Button type="button" variant="secondary" size="sm" leftIcon={<Sparkles className="size-4" aria-hidden="true" />}
        onClick={() => setOpen(true)}>
        AI draft
      </Button>
      {open && (
        <AiNoticeDialog title={title} content={content} onClose={() => setOpen(false)}
          onUse={(draft) => { onUse(draft); setOpen(false) }} />
      )}
    </div>
  )
}

function AiNoticeDialog({ title, content, onClose, onUse }: {
  title: string
  content: string
  onClose: () => void
  onUse: (draft: AiNoticeDraft) => void
}) {
  const id = useId()
  const queryClient = useQueryClient()
  const status = useAiStatus()
  const hasText = content.trim().length > 0
  const [mode, setMode] = useState<AiNoticeMode>('WRITE')
  const [idea, setIdea] = useState('')
  const [language, setLanguage] = useState<AiLanguage>('ENGLISH')
  const ask = useMutation({
    mutationFn: () => draftNotice(mode === 'WRITE'
      ? { mode, language, idea: idea.trim() }
      : { mode, language, title: title.trim(), content: content.trim() }),
    onSettled: () => void queryClient.invalidateQueries({ queryKey: ['ai', 'status'] }),
  })
  const draft = ask.data
  const canAsk = mode === 'WRITE' ? idea.trim().length > 0 : hasText
  const left = status.data ? Math.max(0, status.data.monthlyLimit - status.data.usedThisMonth) : null

  return (
    <Modal
      open
      onClose={onClose}
      size="md"
      title="AI draft"
      description="The AI only writes a suggestion. Read it, change it if needed, then save the notice yourself."
      footer={
        <div className="flex flex-wrap justify-end gap-2">
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          {draft ? (
            <Button onClick={() => onUse(draft)}>Use this</Button>
          ) : (
            <Button isLoading={ask.isPending} disabled={!canAsk} onClick={() => ask.mutate()}>
              {mode === 'WRITE' ? 'Write draft' : 'Translate'}
            </Button>
          )}
        </div>
      }
    >
      <div className="space-y-4">
        {draft ? (
          <div className="space-y-2">
            <p className="text-xs font-medium uppercase tracking-wide text-ink-500">Suggestion</p>
            <div className="rounded-lg border border-ink-100 bg-ink-50 px-3 py-2.5">
              {draft.title && <p className="font-semibold text-ink-900">{draft.title}</p>}
              <p className="mt-1 whitespace-pre-line text-sm text-ink-800">{draft.content}</p>
            </div>
            <p className="text-xs text-ink-500">
              &ldquo;Use this&rdquo; replaces the title and content in the form. Nothing is saved or sent yet.
            </p>
            <button type="button" className="text-sm font-medium text-brand-700 underline" onClick={() => ask.reset()}>
              Try again
            </button>
          </div>
        ) : (
          <>
            <fieldset>
              <legend className="mb-1.5 text-sm font-medium text-ink-700">What should the AI do?</legend>
              <div className="grid gap-2 sm:grid-cols-2">
                <label className="flex items-center gap-2 rounded-lg border border-ink-200 px-3 py-2 text-sm">
                  <input type="radio" name={`${id}-mode`} checked={mode === 'WRITE'} onChange={() => setMode('WRITE')} />
                  Write from my idea
                </label>
                <label className={hasText
                  ? 'flex items-center gap-2 rounded-lg border border-ink-200 px-3 py-2 text-sm'
                  : 'flex items-center gap-2 rounded-lg border border-ink-100 px-3 py-2 text-sm text-ink-400'}>
                  <input type="radio" name={`${id}-mode`} checked={mode === 'TRANSLATE'} disabled={!hasText}
                    onChange={() => setMode('TRANSLATE')} />
                  Translate what I wrote
                </label>
              </div>
            </fieldset>
            {mode === 'WRITE' && (
              <div>
                <label htmlFor={`${id}-idea`} className="mb-1.5 block text-sm font-medium text-ink-700">
                  What is the notice about?
                </label>
                <textarea id={`${id}-idea`} rows={3} maxLength={1000} className={fieldStyles} value={idea}
                  placeholder="School closed on Friday for Diwali; reopens Monday"
                  onChange={(e) => setIdea(e.target.value)} />
                <p className="mt-1 text-xs text-ink-500">
                  No student names, phone numbers or emails: add those yourself after.
                </p>
              </div>
            )}
            <div className="max-w-56">
              <label htmlFor={`${id}-language`} className="mb-1.5 block text-sm font-medium text-ink-700">Language</label>
              <select id={`${id}-language`} className={fieldStyles} value={language}
                onChange={(e) => setLanguage(e.target.value as AiLanguage)}>
                {LANGUAGES.map((l) => <option key={l.value} value={l.value}>{l.label}</option>)}
              </select>
            </div>
          </>
        )}
        {ask.isError && (
          <p role="alert" className="rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm text-danger-700">
            {ask.error instanceof ApiError ? ask.error.message : 'The AI did not answer. Try again in a minute.'}
          </p>
        )}
        {left != null && <p className="text-xs text-ink-500">{left} AI requests left this month.</p>}
      </div>
    </Modal>
  )
}
