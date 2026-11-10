/** A section's eyebrow, h2 and intro, centred; light for the dark sections. */
export function SectionHeading({ eyebrow, title, intro, id, tone = 'dark' }: { eyebrow: string; title: string; intro?: string; id: string; tone?: 'dark' | 'light' }) {
  return (
    <div className="mx-auto max-w-2xl text-center">
      <p className={`text-sm font-semibold uppercase tracking-wider ${tone === 'light' ? 'text-teal-200' : 'text-brand-700'}`}>{eyebrow}</p>
      <h2 id={id} className={`mt-2 text-2xl font-bold tracking-tight sm:text-3xl ${tone === 'light' ? 'text-white' : 'text-ink-950'}`}>{title}</h2>
      {intro && <p className={`mt-3 ${tone === 'light' ? 'text-ink-200' : 'text-ink-600'}`}>{intro}</p>}
    </div>
  )
}
