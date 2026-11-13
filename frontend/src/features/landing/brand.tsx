/**
 * The product's name and its mark -- a PLACEHOLDER logo, drawn here so it can
 * be replaced in one place. Every public page and the sign-in pages read from
 * this file; index.html's <title> and public/manifest.webmanifest carry the
 * name too, so change them with it.
 *
 * <p>To use a designed logo: put the file in public/brand/ and return an
 * <img src="/brand/your-logo.svg" alt="" /> from BrandMark, keeping its size
 * props. Nothing else needs to change.
 */
export const BRAND_NAME = 'EasyFlowSchool'

/**
 * The EasyFlowSchool mark (owner's pick, 2026-11-10): a leafy tree growing
 * from an open book -- learning and growth. Original artwork, drawn here; no
 * tile behind it. The book's navy and gold come from --efs-logo-book and
 * --efs-logo-gold, which dark mode lightens (index.css) so the pages never
 * vanish on a dark background. Decorative (the name sits beside it), so
 * hidden from screen readers. public/favicon.svg, icon.svg and
 * icon-maskable.svg draw a simpler version (fewer, bigger leaves on a white
 * tile) that stays readable at 16 px.
 */
export function BrandMark({ className = 'size-9' }: { className?: string }) {
  return (
    <svg viewBox="0 0 64 64" className={`efs-logo ${className}`} aria-hidden="true" focusable="false">
      <path d="M32 50.5C30.6 45 30.3 39.5 31.3 34.5 31.9 31.5 32 28.5 32 25" fill="none" stroke="#7a4a21" strokeWidth="3.6" strokeLinecap="round" />
      <path d="M31.6 36C29 33 26 31.6 22.5 31" fill="none" stroke="#7a4a21" strokeWidth="2.2" strokeLinecap="round" />
      <path d="M31.9 33C34.6 30.3 37.6 29.2 41.4 29" fill="none" stroke="#7a4a21" strokeWidth="2.2" strokeLinecap="round" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#3f8f2a" transform="translate(24.76 26.94) rotate(-195) scale(1.25)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#7dbb2e" transform="translate(24.54 24.22) rotate(-174) scale(1.25)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#3f8f2a" transform="translate(25.32 21.6) rotate(-153) scale(1.25)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#7dbb2e" transform="translate(26.98 19.43) rotate(-132) scale(1.25)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#3f8f2a" transform="translate(29.31 18.0) rotate(-111) scale(1.25)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#7dbb2e" transform="translate(32.0 17.5) rotate(-90) scale(1.25)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#3f8f2a" transform="translate(34.69 18.0) rotate(-69) scale(1.25)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#7dbb2e" transform="translate(37.02 19.43) rotate(-48) scale(1.25)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#3f8f2a" transform="translate(38.68 21.6) rotate(-27) scale(1.25)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#7dbb2e" transform="translate(39.46 24.22) rotate(-6) scale(1.25)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#3f8f2a" transform="translate(39.24 26.94) rotate(15) scale(1.25)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#7dbb2e" transform="translate(29.59 23.35) rotate(-165) scale(1.05)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#3f8f2a" transform="translate(30.33 22.14) rotate(-132) scale(1.05)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#7dbb2e" transform="translate(31.61 21.53) rotate(-99) scale(1.05)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#3f8f2a" transform="translate(33.02 21.72) rotate(-66) scale(1.05)" />
      <path d="M0 0C2.2-3.6 6.6-4.4 10 0 6.6 4.4 2.2 3.6 0 0Z" fill="#7dbb2e" transform="translate(34.1 22.64) rotate(-33) scale(1.05)" />
      <path d="M31 51C25.5 46 16.5 44.4 7 45.2" fill="none" stroke="var(--efs-logo-book, #1e3a6e)" strokeWidth="2.8" strokeLinecap="round" />
      <path d="M33 51C38.5 46 47.5 44.4 57 45.2" fill="none" stroke="var(--efs-logo-book, #1e3a6e)" strokeWidth="2.8" strokeLinecap="round" />
      <path d="M30.6 54.5C25 50.5 16 49.2 7.5 49.8" fill="none" stroke="var(--efs-logo-gold, #e0a82e)" strokeWidth="2.3" strokeLinecap="round" />
      <path d="M33.4 54.5C39 50.5 48 49.2 56.5 49.8" fill="none" stroke="var(--efs-logo-gold, #e0a82e)" strokeWidth="2.3" strokeLinecap="round" />
      <path d="M32 59C26 54.5 16.5 53.3 7.5 54M32 59C38 54.5 47.5 53.3 56.5 54" fill="none" stroke="var(--efs-logo-book, #1e3a6e)" strokeWidth="2.8" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  )
}

/** The mark and the name together, as on the top bar. */
export function BrandLockup({ tone = 'dark', className = '' }: { tone?: 'dark' | 'light'; className?: string }) {
  return (
    <span className={`flex items-center gap-2.5 ${className}`}>
      <BrandMark />
      <span className={`text-base font-semibold tracking-tight ${tone === 'light' ? 'text-white' : 'text-ink-950'}`}>
        Easy<span className={tone === 'light' ? 'text-teal-200' : 'text-brand-700'}>Flow</span>School
      </span>
    </span>
  )
}
