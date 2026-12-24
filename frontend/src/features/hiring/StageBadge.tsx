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

/** A3: a candidate who applied themselves through the school's apply link. */
export function SourceBadge() {
  return (
    <span className="ml-2 inline-flex items-center rounded-full bg-info-50 px-2 py-0.5 text-xs font-medium text-info-700 ring-1 ring-info-100">
      Apply link
    </span>
  )
}
