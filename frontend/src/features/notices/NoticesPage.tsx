import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Archive, Megaphone, Pin, Plus, Send, Trash2, TriangleAlert } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchClasses } from '@/api/endpoints/academics'
import {
  archiveNotice,
  createNotice,
  deleteNotice,
  fetchNotices,
  publishNotice,
} from '@/api/endpoints/notices'
import { fetchChannelStatus } from '@/api/endpoints/notifications'
import type {
  NoticeAudience,
  NoticeResponse,
  NoticeStatus,
  PublishNoticeResponse,
} from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge, type BadgeTone } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { AiNoticeButton } from '@/features/ai/AiNoticeDialog'
import { useAuth } from '@/features/auth/AuthProvider'
import { useSaved } from '@/lib/useSaved'

const STATUS_TONES: Record<NoticeStatus, BadgeTone> = {
  DRAFT: 'neutral',
  PUBLISHED: 'success',
  ARCHIVED: 'warning',
}

/**
 * Audiences, in the order a school thinks about them.
 *
 * `reachesAccounts` comes from the server per notice rather than being decided
 * here, so this list does not have to be edited when the portal ships.
 */
const AUDIENCES: Array<{ value: NoticeAudience; label: string }> = [
  { value: 'ALL', label: 'Everyone' },
  { value: 'STAFF', label: 'All staff' },
  { value: 'TEACHERS', label: 'Teachers' },
  { value: 'PARENTS', label: 'Parents' },
  { value: 'STUDENTS', label: 'Students' },
  { value: 'CLASS', label: 'One class' },
]

function formatDate(value: string | null): string {
  if (!value) return '--'
  return new Date(value).toLocaleDateString('en-IN', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  })
}

/**
 * Composing, publishing and retiring notices (NOT-1, NOT-2).
 *
 * Two things this screen refuses to be vague about. Publishing is shown as an
 * irreversible act, because it is. And the number of people a notice actually
 * reached is reported from the server's fan-out rather than implied by a
 * success toast -- a notice to parents publishes cleanly and reaches nobody
 * today, and that is exactly the kind of thing a product should say out loud.
 */
export function NoticesPage() {
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canManage = can('notice:manage')

  const [statusFilter, setStatusFilter] = useState<NoticeStatus | ''>('')
  const [showForm, setShowForm] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [lastPublish, setLastPublish] = useState<PublishNoticeResponse | null>(null)

  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [audience, setAudience] = useState<NoticeAudience>('ALL')
  const [targetClassId, setTargetClassId] = useState('')
  const [publishUntil, setPublishUntil] = useState('')
  const [pinned, setPinned] = useState(false)

  const noticesQuery = useQuery({
    queryKey: ['notices', statusFilter],
    queryFn: () => fetchNotices(statusFilter || undefined),
    enabled: canManage,
  })

  const classesQuery = useQuery({
    queryKey: ['academics', 'classes'],
    queryFn: fetchClasses,
    enabled: canManage && audience === 'CLASS',
  })

  const channelsQuery = useQuery({
    queryKey: ['notifications', 'channels'],
    queryFn: fetchChannelStatus,
  })

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['notices'] })
    void queryClient.invalidateQueries({ queryKey: ['notifications'] })
  }

  const button = useSaved()
  const save = useMutation({
    mutationFn: () =>
      createNotice({
        title,
        content,
        audience,
        targetClassId: audience === 'CLASS' ? targetClassId : null,
        targetSectionId: null,
        publishFrom: null,
        // A date input gives a day; the API wants an instant.
        publishUntil: publishUntil ? new Date(publishUntil).toISOString() : null,
        pinned,
      }),
    onSuccess: () => {
      invalidate()
      button.markSavedThen(() => {
        setShowForm(false)
        setTitle('')
        setContent('')
        setPinned(false)
        setPublishUntil('')
      })
    },
  })

  const publish = useMutation({
    mutationFn: publishNotice,
    onSuccess: (result) => {
      setLastPublish(result)
      invalidate()
    },
  })

  const archive = useMutation({ mutationFn: archiveNotice, onSuccess: invalidate })
  const remove = useMutation({ mutationFn: deleteNotice, onSuccess: invalidate })

  async function run(action: () => Promise<unknown>, fallback: string) {
    setError(null)
    try {
      await action()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : fallback)
    }
  }

  if (!canManage) {
    return (
      <PageContainer>
        <PageHeader title="Notices" />
        <EmptyState
          title="You cannot manage notices"
          description="Published notices appear on the notice board."
        />
      </PageContainer>
    )
  }

  const notices = noticesQuery.data?.content ?? []
  const selectedAudience = AUDIENCES.find((option) => option.value === audience)
  const audienceReachesNobody = audience === 'PARENTS' || audience === 'STUDENTS' || audience === 'CLASS'

  return (
    <PageContainer>
      <PageHeader
        title="Notices"
        description="Compose a notice, choose who it is for, then publish it."
        action={
          <Button
            onClick={() => setShowForm((open) => !open)}
            leftIcon={<Plus className="size-4" aria-hidden="true" />}
          >
            New notice
          </Button>
        }
      />

      {/* NOT-5, stated by the server rather than hard-coded here. */}
      {channelsQuery.data?.inAppOnly && (
        <div
          className="mb-4 flex items-start gap-2.5 rounded-lg border border-info-100 bg-info-50 px-4 py-3 text-sm text-info-700"
          role="status"
        >
          <Megaphone className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <p>
            Notices are delivered <strong>in-app only</strong>. Email, SMS and WhatsApp are
            modelled but have no provider configured, so nothing is sent on those channels.
          </p>
        </div>
      )}

      {error && (
        <div
          className="mb-4 rounded-lg border border-danger-100 bg-danger-50 px-4 py-3 text-sm text-danger-600"
          role="alert"
        >
          {error}
        </div>
      )}

      {/* What the last publish actually achieved, in the server's words. */}
      {lastPublish && (
        <div
          className="mb-4 rounded-lg border border-ink-200 bg-white px-4 py-3 text-sm"
          role="status"
        >
          <p className="font-medium text-ink-900">
            &ldquo;{lastPublish.notice.title}&rdquo; published to {lastPublish.recipients}{' '}
            {lastPublish.recipients === 1 ? 'person' : 'people'}
          </p>
          <p className="mt-0.5 text-ink-500">{lastPublish.deliveryNote}</p>
        </div>
      )}

      {showForm && (
        <Card className="mb-6">
          <CardHeader
            title="New notice"
            description="Saved as a draft. Nothing is sent until you publish it."
          />
          <CardBody className="space-y-4">
            {/* The AI only fills the boxes below; Save draft is still the person's (owner, 2026-11-07). */}
            <AiNoticeButton title={title} content={content}
              onUse={(draft) => { if (draft.title) setTitle(draft.title); setContent(draft.content) }} />
            <Input
              label="Title"
              value={title}
              onChange={(event) => setTitle(event.target.value)}
              maxLength={200}
            />

            <div>
              <label
                htmlFor="notice-content"
                className="mb-1.5 block text-sm font-medium text-ink-700"
              >
                Content
              </label>
              <textarea
                id="notice-content"
                value={content}
                onChange={(event) => setContent(event.target.value)}
                rows={5}
                className={fieldStyles}
              />
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <div>
                <label
                  htmlFor="notice-audience"
                  className="mb-1.5 block text-sm font-medium text-ink-700"
                >
                  Audience
                </label>
                <select
                  id="notice-audience"
                  value={audience}
                  onChange={(event) => setAudience(event.target.value as NoticeAudience)}
                  className={fieldStyles}
                >
                  {AUDIENCES.map((option) => (
                    <option key={option.value} value={option.value}>
                      {option.label}
                    </option>
                  ))}
                </select>
              </div>

              {audience === 'CLASS' && (
                <div>
                  <label
                    htmlFor="notice-class"
                    className="mb-1.5 block text-sm font-medium text-ink-700"
                  >
                    Class
                  </label>
                  <select
                    id="notice-class"
                    value={targetClassId}
                    onChange={(event) => setTargetClassId(event.target.value)}
                    className={fieldStyles}
                  >
                    <option value="">Select a class</option>
                    {(classesQuery.data ?? []).map((schoolClass) => (
                      <option key={schoolClass.id} value={schoolClass.id}>
                        {schoolClass.name}
                      </option>
                    ))}
                  </select>
                </div>
              )}

              <Input
                label="Show until"
                type="date"
                value={publishUntil}
                onChange={(event) => setPublishUntil(event.target.value)}
                hint="Leave blank to keep it on the board until archived."
              />
            </div>

            {/* Said BEFORE publishing, not discovered afterwards. */}
            {audienceReachesNobody && (
              <div className="flex items-start gap-2.5 rounded-lg border border-warning-100 bg-warning-50 px-4 py-3 text-sm text-warning-700">
                <TriangleAlert className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                <p>
                  {selectedAudience?.label} have no accounts yet, so nobody will receive an
                  in-app copy. The notice is still published and will reach them when the
                  parent and student portal is enabled.
                </p>
              </div>
            )}

            <label className="flex items-center gap-2 text-sm text-ink-700">
              <input
                type="checkbox"
                checked={pinned}
                onChange={(event) => setPinned(event.target.checked)}
                className="size-4 rounded border-ink-300"
              />
              Pin to the top of the board
            </label>

            <div className="flex gap-2">
              <Button
                isLoading={save.isPending}
                disabled={!title.trim() || !content.trim()}
                onClick={() => void run(() => save.mutateAsync(), 'Could not save the notice')}
                saved={button.saved}
              >
                Save draft
              </Button>
              <Button variant="secondary" onClick={() => setShowForm(false)}>
                Cancel
              </Button>
            </div>
          </CardBody>
        </Card>
      )}

      <Card>
        <CardHeader
          title="All notices"
          description="Drafts are visible here only, never on the board."
          action={
            <select
              value={statusFilter}
              onChange={(event) => setStatusFilter(event.target.value as NoticeStatus | '')}
              aria-label="Filter by status"
              className="rounded-md border border-ink-300 px-2.5 py-1.5 text-sm text-ink-900"
            >
              <option value="">All statuses</option>
              <option value="DRAFT">Drafts</option>
              <option value="PUBLISHED">Published</option>
              <option value="ARCHIVED">Archived</option>
            </select>
          }
        />
        <CardBody className="p-0">
          {noticesQuery.isPending && <TableSkeleton rows={4} columns={4} />}

          {noticesQuery.isError && (
            <ErrorState
              message="The notices could not be loaded."
              onRetry={() => void noticesQuery.refetch()}
            />
          )}

          {noticesQuery.isSuccess && notices.length === 0 && (
            <EmptyState
              title="No notices yet"
              description="Compose one to tell staff or families something."
              icon={<Megaphone className="size-6" aria-hidden="true" />}
              action={<Button onClick={() => setShowForm(true)}>New notice</Button>}
            />
          )}

          {noticesQuery.isSuccess && notices.length > 0 && (
            <ul className="divide-y divide-ink-200">
              {notices.map((notice) => (
                <NoticeRow
                  key={notice.id}
                  notice={notice}
                  onPublish={() =>
                    void run(() => publish.mutateAsync(notice.id), 'Could not publish')
                  }
                  onArchive={() =>
                    void run(() => archive.mutateAsync(notice.id), 'Could not archive')
                  }
                  onDelete={() =>
                    void run(() => remove.mutateAsync(notice.id), 'Could not delete')
                  }
                />
              ))}
            </ul>
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}

function NoticeRow({
  notice,
  onPublish,
  onArchive,
  onDelete,
}: {
  notice: NoticeResponse
  onPublish: () => void
  onArchive: () => void
  onDelete: () => void
}) {
  return (
    <li className="flex flex-col gap-3 px-5 py-4 sm:flex-row sm:items-start sm:justify-between">
      <div className="min-w-0">
        <div className="flex flex-wrap items-center gap-2">
          {notice.pinned && (
            <Pin className="size-3.5 text-brand-600" aria-label="Pinned" />
          )}
          <p className="truncate text-sm font-semibold text-ink-900">{notice.title}</p>
          <Badge tone={STATUS_TONES[notice.status]} withDot>
            {notice.status.toLowerCase()}
          </Badge>
          {notice.status === 'PUBLISHED' && !notice.current && (
            <Badge tone="neutral">not current</Badge>
          )}
        </div>

        <p className="mt-1 line-clamp-2 text-sm text-ink-500">{notice.content}</p>

        <p className="mt-1.5 text-xs text-ink-500">
          For {notice.audienceLabel}
          {!notice.reachesAccounts && ' -- no accounts yet'}
          {notice.publishedAt && ` -- published ${formatDate(notice.publishedAt)}`}
          {notice.publishUntil && ` -- until ${formatDate(notice.publishUntil)}`}
        </p>
      </div>

      <div className="flex shrink-0 gap-2">
        {notice.status === 'DRAFT' && (
          <>
            <Button
              size="sm"
              onClick={onPublish}
              leftIcon={<Send className="size-4" aria-hidden="true" />}
            >
              Publish
            </Button>
            <Button
              size="sm"
              variant="ghost"
              onClick={onDelete}
              aria-label={`Delete ${notice.title}`}
            >
              <Trash2 className="size-4" aria-hidden="true" />
            </Button>
          </>
        )}

        {notice.status === 'PUBLISHED' && (
          <Button
            size="sm"
            variant="dangerOutline"
            onClick={onArchive}
            leftIcon={<Archive className="size-4" aria-hidden="true" />}
          >
            Archive
          </Button>
        )}
      </div>
    </li>
  )
}
