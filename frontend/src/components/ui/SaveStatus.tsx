import { CheckCircle2 } from 'lucide-react'

/**
 * Beside a Save button (owner, 2026-12-07): a faded button only means nothing was changed, so say it in words.
 * "Saved" right after saving, "Not saved yet" while there are changes, otherwise "Nothing changed yet".
 */
export function SaveStatus({ changed, saved, missing }: { changed: boolean; saved: boolean; missing?: string }) {
  if (changed && missing) return <span role="status" className="text-sm font-medium text-warning-700">Not saved yet: {missing}</span>
  if (changed) return <span role="status" className="text-sm font-medium text-warning-700">Not saved yet</span>
  if (saved) {
    return (
      <span role="status" className="inline-flex items-center gap-1 text-sm font-medium text-success-700">
        <CheckCircle2 className="size-4" aria-hidden="true" />Saved
      </span>
    )
  }
  return <span role="status" className="text-sm text-ink-500">Nothing changed yet: this is what is saved. Change something to save again.</span>
}
