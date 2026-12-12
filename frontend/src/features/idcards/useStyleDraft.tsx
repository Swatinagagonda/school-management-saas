import { useMutation, useQueryClient } from '@tanstack/react-query'
import { FileClock } from 'lucide-react'
import { useState } from 'react'
import {
  discardIdCardStyleDraft, saveIdCardStyleDraft, type IdCardStyle, type IdCardStyleOptions,
} from '@/api/endpoints/idCardDesign'
import { Button } from '@/components/ui/Button'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { errorText } from '@/features/students/useStudentPdfs'

type Draft = { name: string; options: IdCardStyleOptions }

/** Where editing starts: the draft when there is one, else the style as saved. */
export function startOf(style: IdCardStyle): Draft {
  return style.draft ? { name: style.draft.name, options: style.draft.options } : { name: style.name, options: style.options }
}

/**
 * "Save as draft" (owner, 2026-12-12: "after editing keep draft option"): the changes are kept on the server with
 * the card, for any admin on any computer, and printing stays as it is until Save or Use for printing. One draft
 * per card; Discard draft goes back to the card as saved.
 */
export function useStyleDraft(style: IdCardStyle, now: Draft, onDiscard: (saved: Draft) => void, onError: (text: string) => void) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const [savedAt, setSavedAt] = useState<string | null>(style.draft?.savedAt ?? null)
  const [kept, setKept] = useState(() => (style.draft ? JSON.stringify(startOf(style)) : null))
  const key = JSON.stringify(now)
  const save = useMutation({
    mutationFn: () => saveIdCardStyleDraft(style.id, now.name.trim(), now.options),
    onSuccess: (view) => {
      setSavedAt(view.draft?.savedAt ?? new Date().toISOString())
      setKept(key)
      void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] })
      toast.success('Draft saved. What prints has not changed.')
    },
    onError: (err) => onError(errorText(err, 'The draft could not be saved.')),
  })
  const discard = useMutation({
    mutationFn: () => discardIdCardStyleDraft(style.id),
    onSuccess: (view) => {
      setSavedAt(null)
      setKept(null)
      void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] })
      onDiscard({ name: view.name, options: view.options })
      toast.success('Draft thrown away. The card is as it was saved.')
    },
    onError: (err) => onError(errorText(err, 'The draft could not be thrown away.')),
  })
  /** Saving the card itself takes the draft in (the server clears it). */
  const cleared = () => { setSavedAt(null); setKept(null) }
  const saved = { name: style.name, options: style.options }
  /** Changes not kept anywhere yet: not in the draft, not in the card. */
  const unsaved = key !== (kept ?? JSON.stringify(saved))

  const button = (
    <Button variant="secondary" onClick={() => save.mutate()} isLoading={save.isPending}
      disabled={!now.name.trim() || key === kept || (!kept && key === JSON.stringify(saved))}
      leftIcon={<FileClock className="size-4" aria-hidden="true" />}>
      Save as draft
    </Button>
  )
  const banner = savedAt && (
    <div role="status" className="flex flex-wrap items-center gap-3 rounded-lg border border-warning-200 bg-warning-50 px-3 py-2 text-sm text-ink-800">
      <FileClock className="size-4 text-warning-700" aria-hidden="true" />
      <span>
        <strong>Draft</strong> saved {new Date(savedAt).toLocaleString()}. Printing still uses the card as last saved.
      </span>
      <Button size="sm" variant="secondary" className="ml-auto" isLoading={discard.isPending}
        onClick={async () => {
          if (await confirm({ title: 'Throw away the draft?', description: 'The card goes back to how it was last saved.',
            confirmLabel: 'Discard draft', tone: 'danger' })) discard.mutate()
        }}>Discard draft</Button>
    </div>
  )
  return { button, banner, unsaved, cleared }
}
