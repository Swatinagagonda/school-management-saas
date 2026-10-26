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
 * Fields draw their own focus: a brand border and a soft halo, shown on any
 * focus (a click into a field is as much a focus as a Tab). They opt out of
 * the global outline in `index.css` so the two never stack.
 *
 * Not a component, so that a screen can still own its own layout and put this
 * on the element it was going to render anyway.
 */
export const fieldStyles =
  'w-full rounded-lg border border-ink-200 bg-white px-3 py-2 text-sm text-ink-900 shadow-xs ' +
  'min-h-10 placeholder:text-ink-500 transition-[border-color,box-shadow] duration-150 ' +
  'hover:border-ink-300 focus:border-brand-500 focus:shadow-focus focus:outline-none ' +
  'focus-visible:outline-none ' +
  'disabled:cursor-not-allowed disabled:bg-ink-50 disabled:text-ink-500 disabled:shadow-none'
