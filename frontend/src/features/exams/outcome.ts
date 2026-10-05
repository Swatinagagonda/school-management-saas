import type { BadgeTone } from '@/components/ui/Badge'
import type { ResultOutcome } from '@/api/types'

/*
 * A result's outcome as every screen and printout words it. The rule itself
 * is the server's (ResultOutcome): these are only its labels, so the results
 * page, the portal and the printouts cannot disagree.
 */

export const OUTCOME_LABELS: Record<ResultOutcome, string> = {
  PASS: 'Pass',
  FAIL: 'Fail',
  INCOMPLETE: 'Incomplete',
  NO_MARKS: 'No marks',
}

export const OUTCOME_TONES: Record<ResultOutcome, BadgeTone> = {
  PASS: 'success',
  FAIL: 'danger',
  INCOMPLETE: 'warning',
  NO_MARKS: 'neutral',
}

/** What an Incomplete result means, wherever it is shown. */
export const INCOMPLETE_NOTE =
  'Incomplete: a paper was missed. There is no pass, fail or position until its marks are entered.'
