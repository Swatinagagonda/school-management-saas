import type { HTMLAttributes, ReactNode } from 'react'
import { cn } from '@/lib/cn'

interface CardProps extends HTMLAttributes<HTMLDivElement> {
  children: ReactNode
  /**
   * - `default`: white surface, hairline border, soft shadow. Most content.
   * - `flat`: no shadow, for cards nested inside another surface.
   * - `interactive`: lifts slightly on hover, for a card that is a link.
   */
  variant?: 'default' | 'flat' | 'interactive'
}

const VARIANTS = {
  default: 'shadow-card',
  flat: '',
  interactive:
    'shadow-card transition-[box-shadow,border-color,transform] duration-200 ' +
    'hover:-translate-y-0.5 hover:border-brand-200 hover:shadow-raised',
}

/** Surface container. Border first, shadow second -- never a heavy one. */
export function Card({ className, children, variant = 'default', ...rest }: CardProps) {
  return (
    <div
      className={cn('rounded-xl border border-ink-200/80 bg-white', VARIANTS[variant], className)}
      {...rest}
    >
      {children}
    </div>
  )
}

interface CardHeaderProps extends Omit<HTMLAttributes<HTMLDivElement>, 'title'> {
  title: ReactNode
  description?: ReactNode
  action?: ReactNode
  /** A small icon in a tinted tile before the title. */
  icon?: ReactNode
}

export function CardHeader({
  title,
  description,
  action,
  icon,
  className,
  ...rest
}: CardHeaderProps) {
  return (
    <div
      className={cn(
        'flex items-start justify-between gap-4 border-b border-ink-100 px-5 py-4',
        className,
      )}
      {...rest}
    >
      <div className="flex min-w-0 items-start gap-3">
        {icon && (
          <span className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-brand-50 text-brand-600 ring-1 ring-brand-100">
            {icon}
          </span>
        )}
        <div className="min-w-0">
          <h3 className="truncate text-[15px] font-semibold leading-6 text-ink-900">{title}</h3>
          {description && <p className="mt-0.5 text-sm text-ink-500">{description}</p>}
        </div>
      </div>
      {action && <div className="shrink-0">{action}</div>}
    </div>
  )
}

/**
 * Default padding that yields to the caller's. `cn` only joins classes, and
 * Tailwind emits `px-5` after `p-0`, so a `p-0` override used to lose to the
 * default on the horizontal axis -- every flush list sat inset in its card.
 */
function bodyPadding(className?: string) {
  const own = className ?? ''
  if (/(^|\s)p-\S+/.test(own)) return ''
  return cn(!/(^|\s)px-\S+/.test(own) && 'px-5', !/(^|\s)py-\S+/.test(own) && 'py-4')
}

export function CardBody({ className, children, ...rest }: Omit<CardProps, 'variant'>) {
  return (
    <div className={cn(bodyPadding(className), className)} {...rest}>
      {children}
    </div>
  )
}

export function CardFooter({ className, children, ...rest }: Omit<CardProps, 'variant'>) {
  return (
    <div
      className={cn('rounded-b-xl border-t border-ink-100 bg-ink-50/60 px-5 py-3', className)}
      {...rest}
    >
      {children}
    </div>
  )
}
