import { useQuery } from '@tanstack/react-query'
import { GraduationCap } from 'lucide-react'
import { useState } from 'react'
import { fetchImageDataUrl } from '@/api/client'
import { useAuth } from '@/features/auth/AuthProvider'
import { cn } from '@/lib/cn'

const SIZES = {
  sm: { box: 'size-8', icon: 'size-4', pad: 'p-1' },
  md: { box: 'size-9', icon: 'size-5', pad: 'p-1.5' },
  // Smaller on a phone, where the banner stacks and every pixel is scroll.
  lg: { box: 'size-12 sm:size-16', icon: 'size-6 sm:size-8', pad: 'p-2' },
}

/**
 * How far from square a logo may be and still fill its circle: up to half as
 * wide again as it is tall, or the other way round.
 */
const FILL_UP_TO = 1.5

/**
 * The school's mark beside its name: its uploaded logo in a white circle, or
 * the graduation cap in a circle when there is no logo, while it loads, or if
 * it cannot be fetched.
 *
 * A logo close to square, such as a photo or a crest, fills the circle like a
 * profile picture (object-cover). A much wider or taller one, such as the
 * school's name written out, is fitted inside with a small margin instead
 * (object-contain), so no words are cut off. Never stretched either way.
 *
 * `label` names it for a screen reader where the school's name is not shown
 * beside it (the collapsed menu); otherwise the name beside it says it all.
 *
 * `onColour` is for sitting on a coloured surface, such as the dashboard
 * banner: the fallback cap becomes a brand mark inside the same white circle
 * the logo gets, instead of a blue gradient circle that would all but vanish
 * against a blue background.
 */
export function SchoolMark({ size = 'md', label, onColour = false }: {
  size?: keyof typeof SIZES
  label?: string
  onColour?: boolean
}) {
  const { user } = useAuth()
  const url = user?.schoolLogoUrl ?? null
  // The address changes with each upload, so the image can be kept for good.
  const logo = useQuery({
    queryKey: ['school-logo', url],
    queryFn: () => fetchImageDataUrl(url!),
    enabled: Boolean(url),
    staleTime: Infinity,
    retry: false,
  })
  // Which picture was measured as close to square; fitted until it is measured.
  const [filling, setFilling] = useState<string | null>(null)
  const s = SIZES[size]

  if (url && logo.data) {
    const src = logo.data
    const fills = filling === src
    return (
      <span className={cn('flex shrink-0 items-center justify-center overflow-hidden rounded-full bg-white shadow-sm ring-1 ring-black/5', s.box, !fills && s.pad)}>
        <img
          src={src}
          alt={label ?? ''}
          className={cn('size-full', fills ? 'object-cover' : 'object-contain')}
          data-testid="school-logo"
          data-fit={fills ? 'fill' : 'fit'}
          onLoad={(event) => {
            const { naturalWidth: w, naturalHeight: h } = event.currentTarget
            const nearSquare = w > 0 && h > 0 && Math.max(w / h, h / w) <= FILL_UP_TO
            setFilling(nearSquare ? src : null)
          }}
        />
      </span>
    )
  }
  return (
    <span
      className={cn(
        'flex shrink-0 items-center justify-center rounded-full',
        onColour
          ? 'bg-white text-brand-600 shadow-sm ring-1 ring-black/5'
          : 'bg-linear-to-br from-brand-400 to-brand-600 text-white shadow-[0_4px_12px_-2px_rgb(37_99_235/0.5)]',
        s.box,
      )}
      role={label ? 'img' : undefined}
      aria-label={label}
    >
      <GraduationCap className={s.icon} aria-hidden="true" />
    </span>
  )
}
