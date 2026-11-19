/**
 * The product's name and its mark, kept here so they can be replaced in one
 * place. Every public page and the sign-in pages read from
 * this file; index.html's <title> and public/manifest.webmanifest carry the
 * name too, so change them with it.
 *
 * <p>To use a designed logo: put the file in public/brand/ and return an
 * <img src="/brand/your-logo.svg" alt="" /> from BrandMark, keeping its size
 * props. Nothing else needs to change.
 */
export const BRAND_NAME = 'EasyFlowSchool'

/**
 * The EasyFlowSchool mark (owner's picture, 2026-11-19): a leafy tree growing from an open book under
 * a gold arc. The owner's own artwork, used as it is: public/brand/logo-tree-{48,96,144}.webp, cut to
 * the drawing with its see-through background, sharp on any screen (1x, 2x, 3x).
 *
 * <p>Sized by height and keeps its own shape (a little wider than tall): a "size-10" from the caller
 * becomes "h-10 w-auto". On a dark background (dark mode, or a dark panel marked efs-on-dark) a soft
 * light edge keeps the navy book visible (index.css). Decorative (the name sits beside it), so hidden
 * from screen readers. The tab and app icons (public/favicon.svg, icon.svg, icon-maskable.svg) are a
 * simple drawn version that stays readable at 16 px.
 */
export function BrandMark({ className = 'size-9' }: { className?: string }) {
  const sized = className.replace(/\bsize-(\S+)/, 'h-$1 w-auto')
  return (
    <img
      src="/brand/logo-tree-96.webp"
      srcSet="/brand/logo-tree-48.webp 1x, /brand/logo-tree-96.webp 2x, /brand/logo-tree-144.webp 3x"
      width={58}
      height={48}
      alt=""
      aria-hidden="true"
      draggable={false}
      className={`efs-logo shrink-0 object-contain ${sized}`}
    />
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
