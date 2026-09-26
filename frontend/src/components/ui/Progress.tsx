import { cn } from '@/lib/cn'

const TONES = {
  brand: 'bg-brand-500',
  success: 'bg-success-500',
  warning: 'bg-warning-500',
  danger: 'bg-danger-500',
  neutral: 'bg-ink-400',
}

/**
 * A horizontal bar for a real proportion (sections marked, fees collected,
 * setup completed). `label` names it for assistive technology; the figure
 * itself is always also shown as text beside it.
 */
export function Progress({
  value,
  max = 1,
  tone = 'brand',
  label,
  className,
  size = 'md',
}: {
  value: number
  max?: number
  tone?: keyof typeof TONES
  label: string
  className?: string
  size?: 'sm' | 'md'
}) {
  const ratio = max > 0 ? Math.min(Math.max(value / max, 0), 1) : 0
  return (
    <div
      role="progressbar"
      aria-label={label}
      aria-valuemin={0}
      aria-valuemax={max}
      aria-valuenow={value}
      className={cn('w-full overflow-hidden rounded-full bg-ink-100', size === 'sm' ? 'h-1.5' : 'h-2', className)}
    >
      <div
        className={cn('h-full rounded-full transition-[width] duration-500 ease-out', TONES[tone])}
        style={{ width: `${ratio * 100}%` }}
      />
    </div>
  )
}
