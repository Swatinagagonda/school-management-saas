import { cn } from '@/lib/cn'
import type { LandingPhoto } from './photos'

/**
 * A main-page photo: WebP in two widths, its own size set so nothing jumps
 * while it loads, and lazy unless it is the first thing on screen.
 */
export function Photo({ photo, sizes, className, eager = false, decorative = false }: {
  photo: LandingPhoto
  /** How wide it is shown, for the browser to pick the smaller file when it can. */
  sizes: string
  className?: string
  /** The top photo only: loads at once. */
  eager?: boolean
  /** Beside words that already say the same: hidden from screen readers. */
  decorative?: boolean
}) {
  const [small, large] = photo.widths
  return (
    <img
      src={`${photo.base}-${large}.webp`}
      srcSet={`${photo.base}-${small}.webp ${small}w, ${photo.base}-${large}.webp ${large}w`}
      sizes={sizes}
      width={photo.width}
      height={photo.height}
      alt={decorative ? '' : photo.alt}
      loading={eager ? 'eager' : 'lazy'}
      decoding="async"
      {...(eager ? { fetchPriority: 'high' as const } : {})}
      className={cn('efs-photo efs-img-wait object-cover', className)}
    />
  )
}
