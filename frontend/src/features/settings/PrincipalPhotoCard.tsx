import { useQuery } from '@tanstack/react-query'
import { fetchImageDataUrl } from '@/api/client'
import { removeMyPhoto, uploadMyPhoto } from '@/api/endpoints/staff'
import { PhotoCard } from '@/components/data/PhotoCard'
import { MY_PHOTO_KEY } from '@/components/ui/myPhotoKey'
import { useAuth } from '@/features/auth/AuthProvider'

/**
 * The principal's own photo on the School profile page (owner, 2026-12-11): shown in the top bar (the dashboard keeps the
 * school logo, owner 2026-12-11). Only the principal sees it, and only their own.
 */
export function PrincipalPhotoCard() {
  const { user } = useAuth()
  const isPrincipal = Boolean(user?.staffMember && user.roles.includes('PRINCIPAL'))
  // The same photo the top bar shows; a change refreshes both.
  const mine = useQuery({
    queryKey: MY_PHOTO_KEY,
    queryFn: () => fetchImageDataUrl('/me/photo'),
    staleTime: Infinity,
    retry: false,
    enabled: isPrincipal,
  })
  if (!isPrincipal || !user) return null
  // A new address after each change, so the picture shown is never the old one.
  const photoUrl = mine.data ? `/me/photo?v=${mine.dataUpdatedAt}` : null
  return (
    <PhotoCard
      title="Principal's photo"
      name={user.fullName}
      firstName={user.firstName}
      photoUrl={photoUrl}
      canEdit
      inputId="principal-photo"
      upload={uploadMyPhoto}
      remove={removeMyPhoto}
      invalidate={MY_PHOTO_KEY}
      hint="Shown at the top of every page. A passport-style photo works best."
    />
  )
}
