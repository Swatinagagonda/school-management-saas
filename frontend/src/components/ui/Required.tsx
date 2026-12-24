/**
 * The red star after a compulsory field's label (owner, 2026-12-16). Drawn by CSS, so the label's own words stay as
 * they are; the field itself carries aria-required for screen readers.
 */
export function Required() {
  return <span className="text-danger-600 after:ml-0.5 after:content-['*']" aria-hidden="true" />
}

/** The line at the top of a form that says what the star means. */
export function RequiredNote() {
  return (
    <p className="text-xs text-ink-500">
      Fields marked <span className="text-danger-600 after:content-['*']" aria-hidden="true" /><span className="sr-only">with a star</span> are compulsory.
    </p>
  )
}
