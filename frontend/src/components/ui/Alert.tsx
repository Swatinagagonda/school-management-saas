import { CircleAlert, CircleCheck, Info, TriangleAlert, type LucideIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import { cn } from '@/lib/cn'

export type AlertTone = 'info' | 'success' | 'warning' | 'danger'

const TONES: Record<AlertTone, { box: string; icon: LucideIcon; iconColor: string }> = {
  info: { box: 'border-info-100 bg-info-50/70 text-info-700', icon: Info, iconColor: 'text-info-600' },
  success: { box: 'border-success-100 bg-success-50/70 text-success-700', icon: CircleCheck, iconColor: 'text-success-600' },
  warning: { box: 'border-warning-100 bg-warning-50/80 text-warning-700', icon: TriangleAlert, iconColor: 'text-warning-600' },
  danger: { box: 'border-danger-100 bg-danger-50/70 text-danger-700', icon: CircleAlert, iconColor: 'text-danger-600' },
}

/**
 * An inline message the user should read before carrying on: a form's
 * refusal, a warning about what an action will do, a trial running out.
 *
 * Unlike a toast it stays until the situation changes. `danger` is announced
 * (role="alert"); the others are ordinary content.
 */
export function Alert({
  tone = 'info',
  title,
  children,
  action,
  className,
  icon,
}: {
  tone?: AlertTone
  title?: ReactNode
  children?: ReactNode
  action?: ReactNode
  className?: string
  icon?: ReactNode
}) {
  const { box, icon: Icon, iconColor } = TONES[tone]
  return (
    <div
      role={tone === 'danger' ? 'alert' : undefined}
      className={cn('flex items-start gap-3 rounded-xl border px-4 py-3 text-sm', box, className)}
    >
      <span className={cn('mt-0.5 shrink-0', iconColor)}>
        {icon ?? <Icon className="size-4" aria-hidden="true" />}
      </span>
      <div className="min-w-0 flex-1">
        {title && <p className="font-semibold">{title}</p>}
        {children && <div className={cn(title && 'mt-0.5', 'opacity-95')}>{children}</div>}
      </div>
      {action && <div className="shrink-0 self-center">{action}</div>}
    </div>
  )
}
