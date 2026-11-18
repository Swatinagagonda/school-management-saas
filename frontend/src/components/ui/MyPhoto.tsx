import { useQuery } from '@tanstack/react-query'
import { fetchImageDataUrl } from '@/api/client'
import { cn } from '@/lib/cn'
import { Avatar } from './Avatar'
import { MY_PHOTO_KEY } from './myPhotoKey'

const SIZES = { sm: 'size-8', md: 'size-9' } as const


/**
 * The signed-in person's own photo for the top bar -- their staff photo, or
 * a student's own -- as a full circle filled from the centre; their initials
 * in a circle when there is none.
 */
export function MyPhoto({ name, size = 'md', tone }: {
  name: string
  size?: keyof typeof SIZES
  tone?: 'brand' | 'light'
}) {
  // No photo (204, an empty answer) is the usual answer for a parent: no retry, no error shown.
  const photo = useQuery({
    queryKey: MY_PHOTO_KEY,
    queryFn: () => fetchImageDataUrl('/me/photo'),
    staleTime: Infinity,
    retry: false,
  })
  if (!photo.data) {
    return <Avatar name={name} size={size} tone={tone} />
  }
  return (
    <span
      className={cn(
        'inline-block shrink-0 overflow-hidden rounded-full bg-ink-100',
        tone === 'light' && 'ring-1 ring-white/40',
        SIZES[size],
      )}
    >
      <img src={photo.data} alt="" className="size-full object-cover object-center" data-testid="my-photo" />
    </span>
  )
}
