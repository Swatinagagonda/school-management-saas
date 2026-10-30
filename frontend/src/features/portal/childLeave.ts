/** One child's leave in the cache: the list and the form's preview both hang off it. */
export function childLeaveKey(childId: string) {
  return ['portal', 'child', childId, 'leave'] as const
}
