import type { ScanResult } from '@/api/types'

/** What our cards carry before the token; anything else is not one of our cards. */
export const CARD_PREFIX = 'SMSTAFF1:'

/** How long the same card is ignored after a scan: long enough to lower it. */
export const REPEAT_COOLDOWN_MS = 4000

/** How long the result stays on screen before the camera view is clear again. */
export const FLASH_MS = 900

export function isOurCard(text: string): boolean {
  return /^SMSTAFF1:[0-9a-f]{32}$/.test(text.trim())
}

/**
 * Stops one card held in front of the camera -- read ten times a second --
 * from being sent ten times. A different card goes straight through.
 */
export class RepeatGuard {
  private readonly seen = new Map<string, number>()
  private readonly cooldownMs: number

  constructor(cooldownMs = REPEAT_COOLDOWN_MS) {
    this.cooldownMs = cooldownMs
  }

  /** True the first time a code is seen, and again once the cooldown has passed. */
  accept(code: string, now: number): boolean {
    const last = this.seen.get(code)
    if (last !== undefined && now - last < this.cooldownMs) return false
    this.seen.set(code, now)
    return true
  }
}

export type FlashKind = 'present' | 'late' | 'duplicate' | 'refused'

/** How a result looks and sounds: green for in, amber for "already", red for refused. */
export function flashKind(result: ScanResult): FlashKind {
  switch (result.outcome) {
    case 'MARKED':
      return result.status === 'LATE' ? 'late' : 'present'
    case 'ALREADY_MARKED':
      return 'duplicate'
    default:
      return 'refused'
  }
}

export function flashTitle(kind: FlashKind): string {
  switch (kind) {
    case 'present':
      return 'Present'
    case 'late':
      return 'Late'
    case 'duplicate':
      return 'Already marked'
    case 'refused':
      return 'Not marked'
  }
}

/** "1 marked present today", "14 marked present today". */
export function countLabel(count: number): string {
  return `${count} marked present today`
}
