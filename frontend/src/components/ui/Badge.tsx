import type { ReactNode } from 'react'
import { cn } from '@/lib/cn'

export type BadgeTone = 'neutral' | 'success' | 'warning' | 'danger' | 'info' | 'brand'

interface BadgeProps {
  tone?: BadgeTone
  children: ReactNode
  className?: string
  /** Renders a small dot before the label -- a second, non-colour signal. */
  withDot?: boolean
}

const TONES: Record<BadgeTone, { chip: string; dot: string }> = {
  neutral: { chip: 'bg-ink-100 text-ink-700 ring-ink-200/80', dot: 'bg-ink-400' },
  success: { chip: 'bg-success-50 text-success-700 ring-success-200/70', dot: 'bg-success-500' },
  warning: { chip: 'bg-warning-50 text-warning-700 ring-warning-200/70', dot: 'bg-warning-500' },
  danger: { chip: 'bg-danger-50 text-danger-700 ring-danger-200/70', dot: 'bg-danger-500' },
  info: { chip: 'bg-info-50 text-info-700 ring-info-100', dot: 'bg-info-500' },
  brand: { chip: 'bg-brand-50 text-brand-700 ring-brand-200/70', dot: 'bg-brand-500' },
}

/**
 * Status chip for attendance, fee status, result pass/fail, and similar.
 *
 * The label always carries the meaning in text. Colour is reinforcement, never
 * the only signal -- roughly 1 in 12 men has some form of colour blindness, and
 * "the red one means unpaid" fails for them.
 */
export function Badge({ tone = 'neutral', children, className, withDot = false }: BadgeProps) {
  const styles = TONES[tone]

  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 rounded-full px-2 py-0.5',
        'text-xs font-medium leading-5 ring-1 ring-inset whitespace-nowrap',
        styles.chip,
        className,
      )}
    >
      {withDot && (
        <span className={cn('size-1.5 rounded-full', styles.dot)} aria-hidden="true" />
      )}
      {children}
    </span>
  )
}
