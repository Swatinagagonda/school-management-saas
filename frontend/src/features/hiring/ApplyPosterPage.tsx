import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, Printer } from 'lucide-react'
import { Link } from 'react-router-dom'
import { fetchApplyLink } from '@/api/endpoints/hiring'
import { Button } from '@/components/ui/Button'
import { QrCode } from '@/components/ui/QrCode'
import { Skeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'

/**
 * A poster for the apply link (owner, 2026-12-16, step A2): "We are hiring", the posts open, a QR code and the link,
 * to print and put up or share as a photo. A QR code is fine here: the no-QR rule is for student ID cards and
 * certificates only.
 */
export function ApplyPosterPage() {
  const { user } = useAuth()
  const settings = useQuery({ queryKey: ['hiring', 'apply-link'], queryFn: fetchApplyLink })
  const s = settings.data

  return (
    <div className="mx-auto max-w-3xl p-4">
      <div className="mb-4 flex items-center justify-between print:hidden">
        <Link to="/hiring" className="inline-flex items-center gap-1 text-sm font-medium text-brand-700 hover:underline">
          <ArrowLeft className="size-4" aria-hidden="true" /> Back to hiring
        </Link>
        <Button leftIcon={<Printer className="size-4" aria-hidden="true" />} disabled={!s?.link || !s.enabled} onClick={() => window.print()}>
          Print poster
        </Button>
      </div>
      {settings.isPending ? <Skeleton className="h-96 w-full" />
        : !s?.link || !s.enabled ? (
          <p className="rounded-lg bg-ink-50 p-4 text-sm text-ink-700">
            The apply link is not open. Open it from Hiring, Apply link, then come back for the poster.
          </p>
        ) : (
          <article className="rounded-2xl border-2 border-ink-900 bg-white p-10 text-center text-ink-900 print:border-0">
            <p className="text-lg font-semibold">{user?.schoolName}</p>
            <h1 className="mt-2 text-5xl font-bold tracking-tight">We are hiring</h1>
            <ul className="mx-auto mt-6 max-w-md space-y-1 text-xl">
              {s.openPosts.map((p) => <li key={p}>{p}</li>)}
            </ul>
            <div className="mt-8 flex justify-center">
              <QrCode value={s.link} size={240} label="QR code for the apply link" />
            </div>
            <p className="mt-4 text-lg font-semibold">Scan to apply</p>
            <p className="mt-1 break-all font-mono text-xs text-ink-600">{s.link}</p>
          </article>
        )}
    </div>
  )
}
