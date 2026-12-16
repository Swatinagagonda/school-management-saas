import { STAGE_LABELS, type HiringStage } from '@/api/endpoints/hiring'
import { Badge, type BadgeTone } from '@/components/ui/Badge'

const TONES: Record<HiringStage, BadgeTone> = {
  APPLIED: 'neutral',
  SHORTLISTED: 'info',
  INTERVIEW: 'info',
  SELECTED: 'brand',
  OFFER_SENT: 'warning',
  JOINED: 'success',
  REJECTED: 'danger',
  WITHDRAWN: 'neutral',
}

export function StageBadge({ stage }: { stage: HiringStage }) {
  return <Badge tone={TONES[stage]}>{STAGE_LABELS[stage]}</Badge>
}
