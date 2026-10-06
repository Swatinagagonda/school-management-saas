import type { HTMLAttributes, ReactNode, Ref, TdHTMLAttributes, ThHTMLAttributes } from 'react'
import { cn } from '@/lib/cn'

/*
 * The table every list screen is built from.
 *
 * Thin wrappers over the real elements, so each screen keeps full control of
 * its columns and cells while header, spacing, row hover and dividers stay
 * identical everywhere. On phones, list screens render cards instead (a
 * five-column table is unusable at 360px); tables that must stay tables --
 * a register, a marks sheet -- scroll inside their own container, never the
 * page.
 */

type Align = 'left' | 'center' | 'right'
const ALIGN: Record<Align, string> = { left: 'text-left', center: 'text-center', right: 'text-right' }

export function Table({
  children,
  className,
  containerClassName,
  containerRef,
}: {
  children: ReactNode
  className?: string
  containerClassName?: string
  /** The scroll box, for a list that measures how wide it is. */
  containerRef?: Ref<HTMLDivElement>
}) {
  return (
    <div ref={containerRef} className={cn('scroll-thin overflow-x-auto', containerClassName)}>
      <table className={cn('w-full border-collapse text-sm', className)}>{children}</table>
    </div>
  )
}

export function THead({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <thead className={cn('border-b border-ink-200 bg-ink-50/80', className)}>
      <tr>{children}</tr>
    </thead>
  )
}

export function Th({
  children,
  align = 'left',
  className,
  ...rest
}: ThHTMLAttributes<HTMLTableCellElement> & { align?: Align }) {
  return (
    <th
      scope="col"
      className={cn(
        'whitespace-nowrap px-5 py-2.5 text-xs font-semibold uppercase tracking-wide text-ink-500',
        ALIGN[align],
        className,
      )}
      {...rest}
    >
      {children}
    </th>
  )
}

export function TBody({ children, className }: { children: ReactNode; className?: string }) {
  return <tbody className={cn('divide-y divide-ink-100', className)}>{children}</tbody>
}

export function Tr({ className, children, ...rest }: HTMLAttributes<HTMLTableRowElement>) {
  return (
    <tr className={cn('transition-colors hover:bg-brand-50/40', className)} {...rest}>
      {children}
    </tr>
  )
}

export function Td({
  children,
  align = 'left',
  className,
  ...rest
}: TdHTMLAttributes<HTMLTableCellElement> & { align?: Align }) {
  return (
    <td className={cn('px-5 py-3.5 align-middle text-ink-700', ALIGN[align], className)} {...rest}>
      {children}
    </td>
  )
}

/** The phone rendering of a list: one tappable card-row per record. */
export function MobileList({ children, className }: { children: ReactNode; className?: string }) {
  return <ul className={cn('divide-y divide-ink-100', className)}>{children}</ul>
}
