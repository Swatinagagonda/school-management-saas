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
 * The EasyFlowSchool mark (owner's pick, 2026-11-10: option C): a rounded "E"
 * whose middle bar is a wave, white on the blue-to-teal tile. Original
 * artwork. Decorative (the name sits next to it), so hidden from screen
 * readers. public/favicon.svg, icon.svg and icon-maskable.svg draw the same.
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
      <path d="M27.5 11.5h-11a3.5 3.5 0 0 0-3.5 3.5v10a3.5 3.5 0 0 0 3.5 3.5h11" fill="none" stroke="#fff"
        strokeWidth="3.4" strokeLinecap="round" strokeLinejoin="round" />
      <path d="M13 20c2.4-2.6 4.6-2.6 7 0s4.6 2.6 7 0" fill="none" stroke="#fff" strokeWidth="3.4" strokeLinecap="round" />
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
