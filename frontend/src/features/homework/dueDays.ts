import type { Homework } from '@/api/types'
import { dayMonth } from '@/lib/dates'

/** "Due today", "Due tomorrow", "Due Mon, 9 Nov": the day it is due, as a family reads it. */
export function dueLabel(dueOn: string, today: string): string {
  if (dueOn === today) return 'Due today'
  const due = new Date(`${dueOn}T00:00:00`)
  const tomorrow = new Date(`${today}T00:00:00`)
  tomorrow.setDate(tomorrow.getDate() + 1)
  if (due.getTime() === tomorrow.getTime()) return 'Due tomorrow'
  return `Due ${dayMonth(due, { weekday: true })}`
}

/** Soonest due first, and homework whose day has passed folded away below, latest first. */
export function splitByDue(items: Homework[], today: string): { coming: Homework[]; earlier: Homework[] } {
  const coming = items.filter((h) => h.dueOn >= today).sort((a, b) => a.dueOn.localeCompare(b.dueOn))
  const earlier = items.filter((h) => h.dueOn < today).sort((a, b) => b.dueOn.localeCompare(a.dueOn))
  return { coming, earlier }
}
