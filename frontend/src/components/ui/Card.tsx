import type { HTMLAttributes, ReactNode } from 'react'
import { cn } from '@/lib/cn'

interface CardProps extends HTMLAttributes<HTMLDivElement> {
  children: ReactNode
}

/** Surface container. Subtle border plus a light shadow, never a heavy one. */
export function Card({ className, children, ...rest }: CardProps) {
  return (
    <div
      className={cn(
        'bg-white rounded-lg border border-ink-200 shadow-card',
        className,
      )}
      {...rest}
    >
      {children}
    </div>
  )
}

interface CardHeaderProps extends HTMLAttributes<HTMLDivElement> {
  title: string
  description?: string
  action?: ReactNode
}

export function CardHeader({
  title,
  description,
  action,
  className,
  ...rest
}: CardHeaderProps) {
  return (
    <div
      className={cn(
        'flex items-start justify-between gap-4 px-5 py-4 border-b border-ink-200',
        className,
      )}
      {...rest}
    >
      <div className="min-w-0">
        <h3 className="text-base font-semibold text-ink-900 truncate">{title}</h3>
        {description && <p className="mt-0.5 text-sm text-ink-500">{description}</p>}
      </div>
      {action && <div className="shrink-0">{action}</div>}
    </div>
  )
}

export function CardBody({ className, children, ...rest }: CardProps) {
  return (
    <div className={cn('px-5 py-4', className)} {...rest}>
      {children}
    </div>
  )
}

export function CardFooter({ className, children, ...rest }: CardProps) {
  return (
    <div
      className={cn('px-5 py-3 border-t border-ink-200 bg-ink-50/50 rounded-b-lg', className)}
      {...rest}
    >
      {children}
    </div>
  )
}
