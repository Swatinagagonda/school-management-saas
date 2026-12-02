import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Columns3, FileSpreadsheet, FileText, Globe, KeyRound, Lock, Plus, Printer, Search, ShieldCheck, Table2, UserCog, UserX, Users,
} from 'lucide-react'
import { useState, type FormEvent, type ReactNode } from 'react'
import { ApiError } from '@/api/client'
import {
  adminAccessApi,
  type AdminAccessAdmin,
  type AdminAccessApi,
  type AdminAccessPage as AdminAccessData,
  type AdminFeatureId,
  type NewAdminRequest,
} from '@/api/endpoints/adminAccess'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Modal } from '@/components/ui/Modal'
import { StatCard } from '@/components/ui/StatCard'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { useToast } from '@/components/ui/ToastProvider'
import { cn } from '@/lib/cn'
import { downloadCsv, downloadExcel, printTable, type ExportRequest } from '@/lib/tableExport'

const BASICS = 'Always on: the dashboard, notices, their own leave, student attendance, and the read-only student, staff, class and timetable lists.'

function errorText(err: unknown, fallback: string) {
  return err instanceof ApiError ? err.message : fallback
}

/** What an admin has, in a few words, for the table. */
export function summary(admin: AdminAccessAdmin, total: number): string {
  if (admin.everything) return 'Everything'
  const count = admin.features.length
  return count === 0 ? 'Only the basics' : `${count} of ${total} permissions`
}

/**
 * Administration › Admin access. The principal chooses which features each school admin may use (2026-11-30).
 * Like the video the owner sent (2026-12-01): a heading with "Add admin", count boxes, then a table with search,
 * Columns, Excel / CSV / PDF / Print, each admin's sign-in switch, and a "Permissions" pop-up with small switches in
 * groups. The server refuses what is switched off, and the admin's menu hides it; a change applies from the admin's
 * next page load. The principal only (role:manage).
 */
export function AdminAccessPage() {
  return (
    <PageContainer>
      <AdminAccessPanel queryKey={['admin-access']} api={adminAccessApi}
        header={{ title: 'Admin access', description: 'Your school\'s admin accounts: their sign-in and what each one may open.' }} />
    </PageContainer>
  )
}

type ColumnId = 'photo' | 'email' | 'phone' | 'adminOf' | 'signIn' | 'access' | 'type'
const COLUMNS: { id: ColumnId; label: string }[] = [
  { id: 'photo', label: 'Photo' },
  { id: 'email', label: 'Email' },
  { id: 'phone', label: 'Phone' },
  { id: 'adminOf', label: 'Admin of' },
  { id: 'signIn', label: 'Sign-in' },
  { id: 'access', label: 'Access' },
  { id: 'type', label: 'Type' },
]
const PAGE_SIZES = [10, 25, 50]

/**
 * The admins, their sign-in and their permissions. The principal's page and the Super Admin's fallback on a
 * school's page are this same panel; they differ only in where it reads and sends, and whether it has the heading.
 */
export function AdminAccessPanel({ queryKey, api, header }: {
  queryKey: readonly unknown[]
  api: AdminAccessApi
  header?: { title: string; description: string }
}) {
  const query = useQuery({ queryKey, queryFn: api.load })
  const [adding, setAdding] = useState(false)
  const [editing, setEditing] = useState<string | null>(null)
  const [resetting, setResetting] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  const [hidden, setHidden] = useState<ColumnId[]>([])
  const [columnsOpen, setColumnsOpen] = useState(false)
  const [size, setSize] = useState(25)
  const [page, setPage] = useState(0)

  const addButton = (
    <button type="button" onClick={() => setAdding(true)} className={BLACK_PILL}>
      <Plus className="size-4" aria-hidden="true" /> Add admin
    </button>
  )
  const heading = header && (
    <PageHeader title={header.title} description={header.description} icon={UserCog} action={addButton} />
  )

  if (query.isPending) return <>{heading}<Skeleton className="h-96 w-full" /></>
  if (query.isError) {
    return <>{heading}<ErrorState message={errorText(query.error, 'The admins could not be loaded.')} onRetry={() => void query.refetch()} /></>
  }

  const data = query.data
  const total = data.groups.reduce((n, g) => n + g.switches.length, 0)
  const canSignIn = data.admins.filter((a) => a.active).length
  const editingAdmin = data.admins.find((a) => a.id === editing) ?? null
  const needle = search.trim().toLowerCase()
  const found = needle
    ? data.admins.filter((a) => [a.name, a.email, a.phone ?? ''].some((v) => v.toLowerCase().includes(needle)))
    : data.admins
  const pages = Math.max(1, Math.ceil(found.length / size))
  const current = Math.min(page, pages - 1)
  const shown = found.slice(current * size, current * size + size)
  const branches = data.campuses.length > 1
  const show = (id: ColumnId) => !hidden.includes(id) && (id !== 'adminOf' || branches)
  const number = (admin: AdminAccessAdmin) => data.admins.indexOf(admin) + 1

  function exportRequest(): ExportRequest<AdminAccessAdmin> {
    return {
      fileName: `school-admins-${new Date().toISOString().slice(0, 10)}`,
      title: 'School admins',
      columns: [
        { header: 'No.', kind: 'number', value: number },
        { header: 'Name', value: (a) => a.name },
        { header: 'Email', value: (a) => a.email },
        { header: 'Phone', value: (a) => a.phone ?? '' },
        ...(branches ? [{ header: 'Admin of', value: (a: AdminAccessAdmin) => a.campusName ?? 'All campuses' }] : []),
        { header: 'Sign-in', value: (a) => (a.active ? 'On' : 'Off') },
        { header: 'Access', value: (a) => summary(a, total) },
        { header: 'Type', value: () => 'Admin' },
      ],
      rows: found,
    }
  }

  return (
    <div className="space-y-5">
      {heading}
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Admins" value={data.admins.length} icon={<Users className="size-5" />} tone="brand" />
        <StatCard label="Everything on" value={data.admins.filter((a) => a.everything).length} icon={<ShieldCheck className="size-5" />} tone="info" />
        <StatCard label="Can sign in" value={canSignIn} icon={<Globe className="size-5" />} tone="success" />
        <StatCard label="Sign-in off" value={data.admins.length - canSignIn} icon={<UserX className="size-5" />} tone="neutral" />
      </div>

      <Card>
        <div className="flex flex-wrap items-center gap-3 px-5 py-4">
          <label className="relative min-w-56 flex-1 sm:max-w-sm">
            <span className="sr-only">Search admins</span>
            <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-400" aria-hidden="true" />
            <input
              type="search"
              placeholder="Search..."
              value={search}
              onChange={(e) => { setSearch(e.target.value); setPage(0) }}
              className="h-10 w-full rounded-full border border-ink-200 bg-white pl-9 pr-4 text-sm outline-none focus:border-brand-500 focus:shadow-focus"
            />
          </label>
          <div className="relative">
            <button type="button" onClick={() => setColumnsOpen((o) => !o)} aria-expanded={columnsOpen}
              className="inline-flex h-10 items-center gap-2 rounded-full bg-ink-100 px-4 text-sm font-semibold text-ink-700 hover:bg-ink-200">
              <Columns3 className="size-4" aria-hidden="true" /> Columns
            </button>
            {columnsOpen && (
              <div className="absolute left-0 z-20 mt-2 w-44 rounded-lg border border-ink-200 bg-white p-2 shadow-raised">
                {COLUMNS.filter((c) => c.id !== 'adminOf' || branches).map((c) => (
                  <label key={c.id} className="flex cursor-pointer items-center gap-2 rounded px-2 py-1.5 text-sm hover:bg-ink-50">
                    <input type="checkbox" checked={show(c.id)}
                      onChange={(e) => setHidden((h) => (e.target.checked ? h.filter((x) => x !== c.id) : [...h, c.id]))} />
                    {c.label}
                  </label>
                ))}
              </div>
            )}
          </div>
          <div className="ml-auto flex flex-wrap items-center gap-2">
            <ExportButton tone="bg-success-50 text-success-700 hover:bg-success-100" icon={<FileSpreadsheet className="size-4" />}
              onClick={() => void downloadExcel(exportRequest())}>Excel</ExportButton>
            <ExportButton tone="bg-warning-50 text-warning-700 hover:bg-warning-100" icon={<Table2 className="size-4" />}
              onClick={() => downloadCsv(exportRequest())}>CSV</ExportButton>
            <ExportButton tone="bg-danger-50 text-danger-700 hover:bg-danger-100" icon={<FileText className="size-4" />}
              onClick={() => printTable(exportRequest())} title="Opens the print view: choose Save as PDF">PDF</ExportButton>
            <ExportButton tone="bg-ink-900 text-white hover:bg-ink-800" icon={<Printer className="size-4" />}
              onClick={() => printTable(exportRequest())}>Print</ExportButton>
            {!header && addButton}
          </div>
        </div>
        {data.admins.length === 0 ? (
          <EmptyState title="No school admins yet" description="Add an admin to share the office work." />
        ) : (
          <>
            <Table>
              <THead>
                <Th>No.</Th>
                {show('photo') && <Th>Photo</Th>}
                <Th>Name</Th>
                {show('email') && <Th>Email</Th>}
                {show('phone') && <Th>Phone</Th>}
                {show('adminOf') && <Th>Admin of</Th>}
                {show('signIn') && <Th align="center">Sign-in</Th>}
                {show('access') && <Th>Access</Th>}
                {show('type') && <Th>Type</Th>}
                <Th align="right">Options</Th>
              </THead>
              <TBody>
                {shown.map((admin) => (
                  <Tr key={admin.id}>
                    <Td className="tabular text-ink-500">{number(admin)}</Td>
                    {show('photo') && <Td><PersonPhoto name={admin.name} photoUrl={admin.photoUrl} size="sm" /></Td>}
                    <Td className="font-semibold text-ink-900">{admin.name}</Td>
                    {show('email') && <Td>{admin.email}</Td>}
                    {show('phone') && <Td>{admin.phone ?? '—'}</Td>}
                    {show('adminOf') && <Td>{admin.campusName ?? 'All campuses'}</Td>}
                    {show('signIn') && <Td align="center"><SignInSwitch admin={admin} queryKey={queryKey} api={api} /></Td>}
                    {show('access') && (
                      <Td>
                        {admin.everything
                          ? <Badge tone="brand">Everything</Badge>
                          : <span className="text-sm text-ink-600">{summary(admin, total)}</span>}
                      </Td>
                    )}
                    {show('type') && <Td><Badge tone="info">Admin</Badge></Td>}
                    <Td align="right">
                      <div className="inline-flex gap-2">
                        <button type="button" onClick={() => setEditing(admin.id)} aria-label={`Permissions of ${admin.name}`}
                          title="Permissions"
                          className="inline-flex size-9 items-center justify-center rounded-full bg-orange-100 text-orange-600 hover:bg-orange-200">
                          <KeyRound className="size-4" aria-hidden="true" />
                        </button>
                        <button type="button" onClick={() => setResetting(admin.id)} aria-label={`Reset password of ${admin.name}`}
                          title="Reset password"
                          className="inline-flex size-9 items-center justify-center rounded-full bg-orange-100 text-orange-600 hover:bg-orange-200">
                          <Lock className="size-4" aria-hidden="true" />
                        </button>
                      </div>
                    </Td>
                  </Tr>
                ))}
              </TBody>
            </Table>
            <div className="flex flex-wrap items-center gap-3 border-t border-ink-100 px-5 py-3 text-sm text-ink-600">
              <label className="flex items-center gap-2">
                Rows
                <select value={size} onChange={(e) => { setSize(Number(e.target.value)); setPage(0) }}
                  className="h-9 rounded-lg border border-ink-200 bg-white px-2 text-sm">
                  {PAGE_SIZES.map((n) => <option key={n} value={n}>{n}</option>)}
                </select>
              </label>
              <span className="tabular">
                {found.length === 0 ? '0 of 0' : `${current * size + 1}–${current * size + shown.length} of ${found.length}`}
              </span>
              {pages > 1 && (
                <div className="ml-auto flex gap-2">
                  <Button variant="secondary" size="sm" disabled={current === 0} onClick={() => setPage(current - 1)}>Previous</Button>
                  <Button variant="secondary" size="sm" disabled={current >= pages - 1} onClick={() => setPage(current + 1)}>Next</Button>
                </div>
              )}
            </div>
          </>
        )}
      </Card>

      <AddAdminModal open={adding} onClose={() => setAdding(false)} queryKey={queryKey} api={api} data={data}
        onAdded={(admin) => { setAdding(false); setEditing(admin.id) }} />
      {resetting && data.admins.some((a) => a.id === resetting) && (
        <ResetPasswordModal admin={data.admins.find((a) => a.id === resetting)!} api={api} onClose={() => setResetting(null)} />
      )}
      {editingAdmin && (
        <PermissionsModal key={editingAdmin.id} admin={editingAdmin} data={data} queryKey={queryKey} api={api}
          onClose={() => setEditing(null)} />
      )}
    </div>
  )
}

function ExportButton({ tone, icon, onClick, title, children }: {
  tone: string
  icon: ReactNode
  onClick: () => void
  title?: string
  children: ReactNode
}) {
  return (
    <button type="button" onClick={onClick} title={title}
      className={cn('inline-flex h-10 items-center gap-2 rounded-full px-4 text-sm font-semibold transition-colors', tone)}>
      {icon}
      {children}
    </button>
  )
}

/** Puts a saved admin back into the page's list, or adds a new one. */
function useStore(queryKey: readonly unknown[]) {
  const queryClient = useQueryClient()
  return (saved: AdminAccessAdmin) =>
    queryClient.setQueryData<AdminAccessData>(queryKey, (page) => page && {
      ...page,
      admins: page.admins.some((a) => a.id === saved.id)
        ? page.admins.map((a) => (a.id === saved.id ? saved : a))
        : [...page.admins, saved],
    })
}

function SignInSwitch({ admin, queryKey, api }: { admin: AdminAccessAdmin; queryKey: readonly unknown[]; api: AdminAccessApi }) {
  const confirm = useConfirm()
  const toast = useToast()
  const store = useStore(queryKey)
  const change = useMutation({
    mutationFn: (on: boolean) => api.signIn(admin.id, on),
    onSuccess: (saved) => {
      store(saved)
      toast.success(saved.active ? `${admin.name} can sign in now.` : `${admin.name} can no longer sign in, and is signed out.`)
    },
    onError: (err) => toast.error(errorText(err, 'The sign-in could not be changed.')),
  })

  async function onChange(on: boolean) {
    if (!on && !(await confirm({
      title: `Switch off sign-in for ${admin.name}?`,
      description: `${admin.name} is signed out straight away and cannot sign in until you switch it on again.`,
      confirmLabel: 'Switch off',
      tone: 'danger',
    }))) return
    change.mutate(on)
  }

  return (
    <Toggle label={`Sign-in for ${admin.name}`} checked={admin.active} disabled={change.isPending}
      onChange={(on) => void onChange(on)} />
  )
}

/** A pill on/off switch, orange as in the owner's video. */
function Toggle({ label, checked, disabled, onChange }: {
  label: string
  checked: boolean
  disabled?: boolean
  onChange: (checked: boolean) => void
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className={cn(
        'relative inline-flex h-6 w-11 shrink-0 cursor-pointer items-center rounded-full transition-colors',
        'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-orange-500',
        'disabled:cursor-wait disabled:opacity-60',
        checked ? 'bg-orange-500' : 'bg-ink-300',
      )}
    >
      <span
        aria-hidden="true"
        className={cn('inline-block size-5 rounded-full bg-white shadow transition-transform',
          checked ? 'translate-x-5.5' : 'translate-x-0.5')}
      />
    </button>
  )
}

const EMPTY = { name: '', email: '', phone: '', password: '' }

/** "Bilal Office" → first name "Bilal", last name "Office"; one word is a first name only. */
export function splitName(name: string): { firstName: string; lastName: string } {
  const words = name.trim().split(/\s+/).filter(Boolean)
  if (words.length <= 1) return { firstName: words[0] ?? '', lastName: '' }
  return { firstName: words.slice(0, -1).join(' '), lastName: words[words.length - 1]! }
}

function AddAdminModal({ open, onClose, onAdded, queryKey, api, data }: {
  data: AdminAccessData
  open: boolean
  onClose: () => void
  onAdded: (admin: AdminAccessAdmin) => void
  queryKey: readonly unknown[]
  api: AdminAccessApi
}) {
  const toast = useToast()
  const store = useStore(queryKey)
  const [form, setForm] = useState(EMPTY)
  const [confirmPassword, setConfirmPassword] = useState('')
  const [photo, setPhoto] = useState<File | null>(null)
  const [campusId, setCampusId] = useState('')
  const [error, setError] = useState<string | null>(null)
  const branches = data.campuses.length > 1
  const set = (field: keyof typeof EMPTY) => (value: string) => setForm((f) => ({ ...f, [field]: value }))

  const add = useMutation({
    mutationFn: async () => {
      const request: NewAdminRequest = {
        ...splitName(form.name), email: form.email, phone: form.phone, password: form.password, campusId: campusId || null,
      }
      const added = await api.add(request)
      if (!photo) return { added, photoFailed: false }
      try {
        return { added: await api.uploadPhoto(added.id, photo), photoFailed: false }
      } catch {
        // The admin is added; only the photo did not go. Said plainly, not as a failed add.
        return { added, photoFailed: true }
      }
    },
    onSuccess: ({ added, photoFailed }) => {
      store(added)
      toast.success(`${added.name} is added. Choose their permissions, then switch sign-in on.`)
      if (photoFailed) toast.error('The photo could not be saved: use a PNG, JPEG or WebP up to 2 MB.')
      setForm(EMPTY)
      setConfirmPassword('')
      setPhoto(null)
      setCampusId('')
      onAdded(added)
    },
    onError: (err) => setError(errorText(err, 'The admin could not be added.')),
  })

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    if (!form.name.trim() || !form.email.trim()) {
      setError('Enter the name and email.')
      return
    }
    if (photo && (photo.size > 2 * 1024 * 1024 || !['image/png', 'image/jpeg', 'image/webp'].includes(photo.type))) {
      setError('The photo must be a PNG, JPEG or WebP, up to 2 MB.')
      return
    }
    if (form.password.length < 10) {
      setError('The password must be at least 10 characters. They change it at their first sign-in.')
      return
    }
    if (form.password !== confirmPassword) {
      setError('The two passwords are not the same.')
      return
    }
    add.mutate()
  }

  return (
    <Modal open={open} onClose={onClose} title="Add admin" size="sm" header="dark"
      description="New admins cannot sign in until Sign-in is switched on.">
      <form onSubmit={onSubmit} noValidate className="space-y-4">
        {error && <Alert tone="danger">{error}</Alert>}
        <div className="grid gap-x-3 gap-y-3 sm:grid-cols-2">
          <Field label="Name" value={form.name} onChange={set('name')} />
          <Field label="Email" type="email" value={form.email} onChange={set('email')} />
          <Field label="Phone" optional type="tel" value={form.phone} onChange={set('phone')} />
          {branches && (
            <label className="block">
              <span className="mb-1.5 block text-sm font-medium text-ink-900">Admin of</span>
              <select value={campusId} onChange={(e) => setCampusId(e.target.value)} className={FIELD}>
                <option value="">All campuses</option>
                {data.campuses.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </label>
          )}
          <label className="block">
            <span className="mb-1.5 block text-sm font-medium text-ink-900">Type</span>
            <select value="ADMIN" onChange={() => undefined} className={FIELD}>
              <option value="ADMIN">Admin</option>
            </select>
          </label>
          <label className={cn('block', !branches && 'sm:col-span-2')}>
            <span className="mb-1.5 block text-sm font-medium text-ink-900">
              Photo<span className="font-normal text-ink-500"> (optional)</span>
            </span>
            <input
              type="file"
              accept="image/png,image/jpeg,image/webp"
              onChange={(e) => setPhoto(e.target.files?.[0] ?? null)}
              className={cn(FIELD, 'py-1.5 file:mr-3 file:rounded-lg file:border-0 file:bg-stone-100 file:px-3 file:py-1.5 file:text-sm file:font-medium file:text-zinc-800')}
            />
          </label>
          <Field label="Password" type="password" autoComplete="new-password" value={form.password} onChange={set('password')} />
          <Field label="Confirm password" type="password" autoComplete="new-password" value={confirmPassword} onChange={setConfirmPassword} />
        </div>
        {campusId && (data.noCampus.students > 0 || data.noCampus.staff > 0) && (
          <Alert tone="warning">{noCampusWarning(data.noCampus)}</Alert>
        )}
        <div className="flex justify-end gap-3 pt-2">
          <button type="button" onClick={onClose}
            className="inline-flex h-10 items-center rounded-full border border-stone-300 bg-stone-100 px-5 text-sm font-semibold text-zinc-800 hover:bg-stone-200">
            Cancel
          </button>
          <button type="submit" disabled={add.isPending} className={BLACK_PILL}>
            {add.isPending ? 'Adding…' : 'Add admin'}
          </button>
        </div>
      </form>
    </Modal>
  )
}

const BLACK_PILL = 'inline-flex h-10 items-center gap-2 rounded-full bg-[#18181b] px-5 text-sm font-semibold text-white shadow-sm hover:bg-black disabled:opacity-60'

/** The lock button: a new password the admin must change at their next sign-in; they are signed out. */
function ResetPasswordModal({ admin, api, onClose }: { admin: AdminAccessAdmin; api: AdminAccessApi; onClose: () => void }) {
  const toast = useToast()
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const reset = useMutation({
    mutationFn: () => api.resetPassword(admin.id, password),
    onSuccess: () => {
      toast.success(`${admin.name}'s password is reset. They change it at their next sign-in.`)
      onClose()
    },
    onError: (err) => setError(errorText(err, 'The password could not be reset.')),
  })

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    if (password.length < 10) {
      setError('The password must be at least 10 characters.')
      return
    }
    if (password !== confirmPassword) {
      setError('The two passwords are not the same.')
      return
    }
    reset.mutate()
  }

  return (
    <Modal open onClose={onClose} title={`Reset password of ${admin.name}`} size="sm" header="dark"
      description="They are signed out now, and must choose their own password at their next sign-in.">
      <form onSubmit={onSubmit} noValidate className="space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        <Field label="New password" type="password" autoComplete="new-password" value={password} onChange={setPassword} />
        <Field label="Confirm password" type="password" autoComplete="new-password" value={confirmPassword} onChange={setConfirmPassword} />
        <div className="flex justify-end gap-3 pt-2">
          <button type="button" onClick={onClose}
            className="inline-flex h-10 items-center rounded-full border border-stone-300 bg-stone-100 px-5 text-sm font-semibold text-zinc-800 hover:bg-stone-200">
            Cancel
          </button>
          <button type="submit" disabled={reset.isPending} className={BLACK_PILL}>
            {reset.isPending ? 'Resetting…' : 'Reset password'}
          </button>
        </div>
      </form>
    </Modal>
  )
}

/** "N students and N staff have no campus": a branch admin will not see them (owner, 2026-12-01). */
export function noCampusWarning({ students, staff }: { students: number; staff: number }): string {
  const people = (n: number, one: string, many: string) => `${n} ${n === 1 ? one : many}`
  return `${people(students, 'student', 'students')} and ${people(staff, 'staff member', 'staff')} have no campus. `
    + 'An admin of one campus will not see them: give them a campus first.'
}

const FIELD = 'h-10 w-full rounded-xl border border-ink-200 bg-white px-3.5 text-sm text-ink-900 outline-none transition-colors focus:border-orange-400 focus:ring-2 focus:ring-orange-100'

/** A field as in the owner's video: a plain label, "(optional)" in grey, a rounded box. */
function Field({ label, optional, type = 'text', value, onChange, autoComplete }: {
  label: string
  optional?: boolean
  type?: string
  value: string
  onChange: (value: string) => void
  autoComplete?: string
}) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-sm font-medium text-ink-900">
        {label}{optional && <span className="font-normal text-ink-500"> (optional)</span>}
      </span>
      <input type={type} value={value} autoComplete={autoComplete} onChange={(e) => onChange(e.target.value)} className={FIELD} />
    </label>
  )
}

function PermissionsModal({ admin, data, onClose, queryKey, api }: {
  admin: AdminAccessAdmin
  data: AdminAccessData
  onClose: () => void
  queryKey: readonly unknown[]
  api: AdminAccessApi
}) {
  const confirm = useConfirm()
  const toast = useToast()
  const store = useStore(queryKey)
  const [features, setFeatures] = useState<AdminFeatureId[]>(admin.features)
  const [campusId, setCampusId] = useState(admin.campusId ?? '')
  const branch = campusId !== ''
  const wholeSchool = (id: AdminFeatureId) => data.wholeSchool.includes(id)
  const [error, setError] = useState<string | null>(null)
  const changed = [...features].sort().join() !== [...admin.features].sort().join() || campusId !== (admin.campusId ?? '')

  const save = useMutation({
    mutationFn: () => api.save(admin.id, branch ? features.filter((f) => !wholeSchool(f)) : features, campusId || null),
    onSuccess: (saved) => {
      store(saved)
      toast.success(`${admin.name}'s access is saved. It applies from their next page load.`)
      onClose()
    },
    onError: (err) => setError(errorText(err, 'The access could not be saved.')),
  })

  async function onSave() {
    setError(null)
    const lost = data.groups.flatMap((g) => g.switches)
      .filter((s) => admin.features.includes(s.id) && !features.includes(s.id)).map((s) => s.label)
    if (lost.length > 0 && !(await confirm({
      title: `Take away access from ${admin.name}?`,
      description: `${admin.name} will no longer be able to use: ${lost.join(', ')}.`,
      confirmLabel: 'Save',
      tone: 'danger',
    }))) return
    save.mutate()
  }

  async function onCancel() {
    if (changed && !(await confirm({
      title: 'Leave without saving?',
      description: `The changes for ${admin.name} are not saved yet.`,
      confirmLabel: 'Leave without saving',
    }))) return
    onClose()
  }

  const toggle = (id: AdminFeatureId, on: boolean) => setFeatures((f) => (on ? [...f, id] : f.filter((x) => x !== id)))
  // All on: every switch, and Full school figures (the first of a choice); never Settings or AI for a branch admin.
  const all = data.groups.flatMap((g) => (g.choice ? g.switches.slice(0, 1) : g.switches).map((s) => s.id))
    .filter((id) => !(branch && wholeSchool(id)))

  return (
    <Modal open onClose={() => void onCancel()} title={`Permissions of ${admin.name}`} size="md"
      description="What this admin may open. Changes apply at their next page load."
      footer={
        <div className="flex w-full items-center justify-between gap-3">
          <div className="flex gap-2">
            <Button variant="ghost" size="sm" onClick={() => setFeatures(all)}>All on</Button>
            <Button variant="ghost" size="sm" onClick={() => setFeatures([])}>All off</Button>
          </div>
          <div className="flex items-center gap-3">
            {changed && <span className="text-xs text-warning-700">Not saved yet</span>}
            <Button variant="secondary" onClick={() => void onCancel()}>Cancel</Button>
            <Button onClick={() => void onSave()} isLoading={save.isPending} disabled={!changed}>Save</Button>
          </div>
        </div>
      }>
      <div className="space-y-5">
        {!admin.active && <Alert tone="warning">{admin.name} cannot sign in yet. Switch Sign-in on in the table when ready.</Alert>}
        {error && <Alert tone="danger">{error}</Alert>}
        {data.groups.map((group) => group.choice ? (
          <fieldset key={group.id} className="space-y-3">
            <legend className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-500">{group.label}</legend>
            {data.campuses.length > 1 && (
              <label className="block max-w-sm">
                <span className="mb-1.5 block text-sm font-medium text-ink-900">Admin of</span>
                <select
                  aria-label="Admin of"
                  value={campusId}
                  onChange={(e) => {
                    setCampusId(e.target.value)
                    // A branch admin cannot have the whole-school switches.
                    if (e.target.value) setFeatures((f) => f.filter((x) => !wholeSchool(x)))
                  }}
                  className={FIELD}
                >
                  <option value="">All campuses</option>
                  {data.campuses.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </select>
                {branch && (
                  <span className="mt-1.5 block text-xs text-ink-500">
                    They see and change only this campus. Settings and AI change every campus, so they stay off.
                  </span>
                )}
              </label>
            )}
            {branch && (data.noCampus.students > 0 || data.noCampus.staff > 0) && (
              <Alert tone="warning">{noCampusWarning(data.noCampus)}</Alert>
            )}
            <label className="block max-w-sm">
              <span className="mb-1.5 block text-sm font-medium text-ink-900">Dashboard details</span>
              <select
                aria-label="Dashboard details"
                value={group.switches.find((s) => features.includes(s.id))?.id ?? ''}
                onChange={(e) => {
                  const others = features.filter((f) => !group.switches.some((s) => s.id === f))
                  setFeatures(e.target.value ? [...others, e.target.value as AdminFeatureId] : others)
                }}
                className={FIELD}
              >
                <option value="">No money figures</option>
                {group.switches.map((s) => <option key={s.id} value={s.id}>{s.label}</option>)}
              </select>
              <span className="mt-1.5 block text-xs text-ink-500">
                {group.switches.find((s) => features.includes(s.id))?.description
                  ?? 'The dashboard shows no amounts.'}
              </span>
            </label>
          </fieldset>
        ) : (
          <fieldset key={group.id}>
            <legend className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-500">{group.label}</legend>
            <div className="grid gap-x-6 sm:grid-cols-2">
              {group.switches.map((s) => (
                <div key={s.id} className="flex items-center justify-between gap-3 border-b border-ink-100 py-2" title={s.description}>
                  <span className="text-sm text-ink-800">{s.label}</span>
                  <Toggle label={s.label} checked={features.includes(s.id) && !(branch && wholeSchool(s.id))}
                    disabled={branch && wholeSchool(s.id)} onChange={(on) => toggle(s.id, on)} />
                </div>
              ))}
            </div>
          </fieldset>
        ))}
        <p className="text-xs text-ink-600">{BASICS}</p>
      </div>
    </Modal>
  )
}
