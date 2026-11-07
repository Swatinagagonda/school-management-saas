import type { AiFeature } from '@/api/types'

/** What each AI request was for, in words. */
export const AI_FEATURE_LABELS: Record<AiFeature, string> = {
  NOTICE: 'Notice writer',
  REMARKS: 'Report card remarks',
  HELP: 'Help answers',
}
