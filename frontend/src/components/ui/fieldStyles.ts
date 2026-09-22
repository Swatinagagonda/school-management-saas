/**
 * The class string for a bare `<input>`, `<select>` or `<textarea>`.
 *
 * The `Input` primitive handles a labelled field with hint and error text.
 * Plenty of screens need a control without that scaffolding -- a month picker
 * in a filter bar, a class selector above a grid -- and ten of them had each
 * declared their own `inputStyles` constant holding the same string.
 *
 * Collapsed into one definition so the next change to how a control looks is
 * one edit rather than fourteen -- and so the copies cannot drift apart, which
 * they had already begun to: some carried `shadow-sm` and a hover border,
 * others did not, for controls sitting side by side on the same screen.
 *
 * No focus style here. `index.css` rings every `:focus-visible` element in the
 * base layer, and a utility on top of that would paint a second indicator
 * around the first.
 *
 * Not a component, so that a screen can still own its own layout and put this
 * on the element it was going to render anyway.
 */
export const fieldStyles =
  'w-full rounded-md border border-ink-300 bg-white px-3 py-2 text-sm text-ink-900 ' +
  'min-h-10 transition-colors hover:border-ink-400 ' +
  'disabled:cursor-not-allowed disabled:bg-ink-100 disabled:text-ink-500'
