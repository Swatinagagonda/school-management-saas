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
 * Two curved strokes on a rounded square: the pages of an open book that also
 * read as a flowing line. Original artwork, decorative (the name sits next to
 * it), so it is hidden from screen readers.
 */
export function BrandMark({ className = 'size-9' }: { className?: string }) {
  return (
    <svg viewBox="0 0 40 40" className={className} aria-hidden="true" focusable="false">
      <defs>
        <linearGradient id="efs-mark" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#1d4ed8" />
          <stop offset="1" stopColor="#0d9488" />
        </linearGradient>
      </defs>
      <rect width="40" height="40" rx="11" fill="url(#efs-mark)" />
      <path d="M9 27c4-5 7.5-5 11 0s7 5 11 0" fill="none" stroke="#fff" strokeWidth="3" strokeLinecap="round" />
      <path d="M9 18c4-5 7.5-5 11 0s7 5 11 0" fill="none" stroke="#fff" strokeOpacity="0.7" strokeWidth="3" strokeLinecap="round" />
      <circle cx="20" cy="11" r="2.4" fill="#fff" />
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
