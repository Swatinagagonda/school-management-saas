import { useQuery } from '@tanstack/react-query'
import { fetchImageDataUrl } from '@/api/client'
import { cn } from '@/lib/cn'
import { Avatar } from './Avatar'

const SIZES = {
  sm: 'size-8',
  md: 'size-9',
  lg: 'size-12',
  xl: 'size-24',
} as const

/**
 * A person's photo, or their initials when there is none (or it will not load).
 *
 * The image comes through the signed-in API client and is cached by its
 * versioned path, so a list of 25 students fetches each photo once, and a new
 * upload (new path) is never hidden behind the old one.
 */
export function PersonPhoto({
  name,
  photoUrl,
  size = 'md',
  className,
}: {
  name: string
  photoUrl?: string | null
  size?: keyof typeof SIZES
  className?: string
}) {
  const image = useQuery({
    queryKey: ['image', photoUrl],
    queryFn: () => fetchImageDataUrl(photoUrl!),
    enabled: Boolean(photoUrl),
    staleTime: Infinity,
    retry: false,
  })
  const src = image.data ?? null

  if (!photoUrl || !src) {
    return (
      <Avatar
        name={name}
        size={size === 'xl' ? 'lg' : size}
        className={cn(size === 'xl' && 'size-24 text-2xl', className)}
      />
    )
  }
  // A full circle whatever the upload's shape: the picture fills it from the
  // centre (object-cover) and the circle crops what does not fit.
  return (
    <span className={cn('inline-block shrink-0 overflow-hidden rounded-full bg-ink-100', SIZES[size], className)}>
      <img src={src} alt="" className="size-full object-cover object-center" data-testid="person-photo" />
    </span>
  )
}
