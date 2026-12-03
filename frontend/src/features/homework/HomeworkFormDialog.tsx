import { useQuery } from '@tanstack/react-query'
import { Camera, FileText, Image as ImageIcon, Paperclip, X } from 'lucide-react'
import { useEffect, useMemo, useRef, useState } from 'react'
import { ApiError } from '@/api/client'
import {
  fetchHomeworkOptions,
  fetchNextSchoolDay,
  postHomework,
  removeHomeworkFile,
  sendHomeworkNow,
  updateHomework,
  uploadHomeworkFile,
} from '@/api/endpoints/homework'
import type { Homework, HomeworkPostOption } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { localToday } from '@/lib/dates'
import { sectionLabel } from '@/lib/sectionLabel'
import { ACCEPT, MAX_FILES, prepare, refuseReason, showSize, type ReadyFile } from './attachments'

interface Picked extends ReadyFile {
  key: string
}

function unique<T>(items: T[], key: (item: T) => string): T[] {
  const seen = new Set<string>()
  return items.filter((item) => (seen.has(key(item)) ? false : (seen.add(key(item)), true)))
}

function message(error: unknown, fallback: string): string {
  return error instanceof ApiError || error instanceof Error ? error.message : fallback
}

/**
 * Post homework, or change your own (owner, 2026-11-06). Phone first: a teacher takes a photo of the
 * board or the textbook page and posts it from the classroom.
 *
 * Filled in for you, and shown as such, each one changeable: the subject when you teach only one in that
 * class, the section when there is only one, and the due day as the next school day.
 */
export function HomeworkFormDialog({
  open,
  editing,
  prefill = null,
  onClose,
  onSaved,
}: {
  open: boolean
  /** The homework being changed; none to post a new one. */
  editing: Homework | null
  /** A new homework filled in from an AI draft (2026-11-28): the class, the subject and the text, all changeable. */
  prefill?: { classId: string; subjectId: string; body: string } | null
  onClose: () => void
  /** After saving: a note when some attachment could not be added. */
  onSaved: (problem: string | null) => void
}) {
  const optionsQuery = useQuery({ queryKey: ['homework', 'options'], queryFn: fetchHomeworkOptions, enabled: open })
  const nextDayQuery = useQuery({ queryKey: ['homework', 'next-school-day', localToday()], queryFn: () => fetchNextSchoolDay(), enabled: open })
  const options = useMemo(() => optionsQuery.data ?? [], [optionsQuery.data])

  const [classId, setClassId] = useState('')
  const [subjectId, setSubjectId] = useState('')
  const [sectionIds, setSectionIds] = useState<string[]>([])
  const [body, setBody] = useState('')
  const [dueOn, setDueOn] = useState('')
  const [dueFilled, setDueFilled] = useState(false)
  // The next school day is filled in once per opening; clearing the field leaves it clear.
  const [dueDefaulted, setDueDefaulted] = useState(false)
  const [picked, setPicked] = useState<Picked[]>([])
  const [removed, setRemoved] = useState<string[]>([])
  const [error, setError] = useState<string | null>(null)
  const [urgent, setUrgent] = useState(false)
  const [saving, setSaving] = useState(false)
  const photoInput = useRef<HTMLInputElement>(null)
  const fileInput = useRef<HTMLInputElement>(null)

  // A fresh form each time it opens: the homework's own values, or empty ones.
  useEffect(() => {
    if (!open) return
    setClassId(editing?.classId ?? prefill?.classId ?? '')
    setSubjectId(editing?.subjectId ?? prefill?.subjectId ?? '')
    setSectionIds(editing?.sections.map((s) => s.id) ?? [])
    setBody(editing?.body ?? prefill?.body ?? '')
    setDueOn(editing?.dueOn ?? '')
    setDueFilled(false)
    setDueDefaulted(!!editing)
    setPicked([])
    setRemoved([])
    setError(null)
    setUrgent(false)
  }, [open, editing, prefill])

  const classes = useMemo(() => unique(options, (o) => o.classId), [options])
  const subjects = useMemo(() => unique(options.filter((o) => o.classId === classId), (o) => o.subjectId), [options, classId])
  const sections = useMemo(
    () => options.filter((o) => o.classId === classId && o.subjectId === subjectId),
    [options, classId, subjectId],
  )

  // One class: chosen for you.
  useEffect(() => {
    if (!editing && !classId && classes.length === 1) setClassId(classes[0]!.classId)
  }, [editing, classId, classes])

  // The due day: the next school day, unless the teacher has picked one.
  useEffect(() => {
    if (open && !dueDefaulted && nextDayQuery.data) {
      setDueOn(nextDayQuery.data)
      setDueFilled(true)
      setDueDefaulted(true)
    }
  }, [open, dueDefaulted, nextDayQuery.data])

  function chooseClass(id: string) {
    setClassId(id)
    const theirs = unique(options.filter((o) => o.classId === id), (o) => o.subjectId)
    chooseSubject(id, theirs.length === 1 ? theirs[0]!.subjectId : '')
  }

  function chooseSubject(forClass: string, id: string) {
    setSubjectId(id)
    const theirs = options.filter((o) => o.classId === forClass && o.subjectId === id)
    setSectionIds(theirs.length === 1 ? [theirs[0]!.sectionId] : [])
  }

  // When the class was chosen for you, the subject and section follow it the same way.
  useEffect(() => {
    if (!editing && classId && !subjectId && subjects.length === 1) chooseSubject(classId, subjects[0]!.subjectId)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [editing, classId, subjectId, subjects])

  // From an AI draft the class and subject come filled in; one section is then ticked for you too.
  useEffect(() => {
    if (open && prefill && !editing && sectionIds.length === 0 && sections.length === 1) setSectionIds([sections[0]!.sectionId])
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, prefill, editing, sections])

  const kept = (editing?.files ?? []).filter((f) => !removed.includes(f.id))
  const room = MAX_FILES - kept.length - picked.length

  async function add(list: FileList | null) {
    if (!list || list.length === 0) return
    setError(null)
    const chosen = Array.from(list)
    if (chosen.length > room) {
      setError(`A homework can have at most ${MAX_FILES} attachments.`)
      return
    }
    const ready: Picked[] = []
    for (const file of chosen) {
      const before = refuseReason({ type: file.type, size: file.type.startsWith('image/') ? 0 : file.size })
      if (before) {
        setError(`${file.name}: ${before}`)
        return
      }
      const prepared = await prepare(file)
      const after = refuseReason({ type: prepared.blob.type || file.type, size: prepared.blob.size })
      if (after) {
        setError(`${file.name}: ${after}`)
        return
      }
      ready.push({ ...prepared, key: `${Date.now()}-${Math.random()}` })
    }
    setPicked((current) => [...current, ...ready])
  }

  const subjectAuto = !editing && subjects.length === 1
  const sectionAuto = !editing && sections.length === 1
  const canSave = classId && subjectId && sectionIds.length > 0 && body.trim() && dueOn && !saving

  async function save() {
    setError(null)
    setSaving(true)
    const payload = { sectionIds, subjectId, body: body.trim(), dueOn }
    let saved: Homework
    try {
      saved = editing ? await updateHomework(editing.id, payload) : await postHomework(payload)
    } catch (e) {
      setError(message(e, 'The homework could not be saved.'))
      setSaving(false)
      return
    }
    // The homework is saved; an attachment that fails is reported, not lost silently.
    const problems: string[] = []
    for (const id of removed) {
      try {
        await removeHomeworkFile(id)
      } catch (e) {
        problems.push(message(e, 'An attachment could not be removed.'))
      }
    }
    for (const file of picked) {
      try {
        await uploadHomeworkFile(saved.id, file.blob, file.name)
      } catch (e) {
        problems.push(`${file.name}: ${message(e, 'could not be attached.')}`)
      }
    }
    // Urgent: sent once the attachments are in, so families who open it see them.
    if (urgent && !editing) {
      try {
        await sendHomeworkNow(saved.id)
      } catch (e) {
        problems.push(`It was not sent to families now: ${message(e, 'please try again.')}`)
      }
    }
    setSaving(false)
    onSaved(problems.length ? `The homework is saved, but: ${problems.join(' ')}` : null)
  }

  const noAssignments = optionsQuery.isSuccess && options.length === 0

  return (
    <Modal
      open={open}
      onClose={saving ? () => undefined : onClose}
      title={editing ? 'Change homework' : 'Post homework'}
      description={editing ? `${editing.subjectName} · ${editing.className}` : 'For your own class and subject.'}
      size="md"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={saving}>
            Cancel
          </Button>
          <Button onClick={() => void save()} disabled={!canSave || noAssignments} isLoading={saving}>
            {editing ? 'Save changes' : 'Post homework'}
          </Button>
        </>
      }
    >
      {noAssignments ? (
        <Alert tone="warning">
          You have no class and subject this year, so there is nothing to post for. The office sets these under
          Teachers &amp; staff.
        </Alert>
      ) : (
        <div className="space-y-4">
          {error && <Alert tone="danger">{error}</Alert>}

          {!editing && (
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="text-sm">
              <label className="block">
                <span className="mb-1 block font-medium text-ink-800">Class</span>
                <select className={fieldStyles} value={classId} onChange={(e) => chooseClass(e.target.value)}>
                  <option value="">Choose the class</option>
                  {classes.map((c) => (
                    <option key={c.classId} value={c.classId}>
                      {c.className}
                    </option>
                  ))}
                </select>
              </label>
                {classes.length === 1 && <span className="mt-1 block text-xs text-ink-500">Your only class, filled in for you.</span>}
              </div>
              <div className="text-sm">
              <label className="block">
                <span className="mb-1 block font-medium text-ink-800">Subject</span>
                <select
                  className={fieldStyles}
                  value={subjectId}
                  disabled={!classId}
                  onChange={(e) => chooseSubject(classId, e.target.value)}
                >
                  <option value="">Choose the subject</option>
                  {subjects.map((s) => (
                    <option key={s.subjectId} value={s.subjectId}>
                      {s.subjectName}
                    </option>
                  ))}
                </select>
              </label>
                {subjectAuto && (
                  <span className="mt-1 block text-xs text-ink-500">The only subject you teach in this class, filled in for you.</span>
                )}
              </div>
            </div>
          )}

          {subjectId && (
            <fieldset>
              <legend className="mb-1 text-sm font-medium text-ink-800">Sections</legend>
              <div className="flex flex-wrap gap-2">
                {sections.map((s: HomeworkPostOption) => {
                  const checked = sectionIds.includes(s.sectionId)
                  return (
                    <label
                      key={s.sectionId}
                      className="flex min-h-10 cursor-pointer items-center gap-2 rounded-lg border border-ink-200 px-3 py-2 text-sm text-ink-800 has-[:checked]:border-brand-300 has-[:checked]:bg-brand-50"
                    >
                      <input
                        type="checkbox"
                        className="size-4"
                        checked={checked}
                        onChange={() =>
                          setSectionIds((current) =>
                            checked ? current.filter((id) => id !== s.sectionId) : [...current, s.sectionId],
                          )
                        }
                      />
                      {sectionLabel(s.sectionName)}
                    </label>
                  )
                })}
              </div>
              <p className="mt-1 text-xs text-ink-500">
                {sectionAuto ? 'Your only section for this subject, ticked for you.' : 'Tick each section it is for.'}
              </p>
            </fieldset>
          )}

          <label className="block text-sm">
            <span className="mb-1 block font-medium text-ink-800">Homework</span>
            <textarea
              className={`${fieldStyles} min-h-28`}
              value={body}
              maxLength={4000}
              placeholder="For example: Page 42, questions 1 to 5. Learn the new words."
              onChange={(e) => setBody(e.target.value)}
            />
          </label>

          <div className="text-sm">
          <label className="block">
            <span className="mb-1 block font-medium text-ink-800">Due on</span>
            <span className="block w-48">
              <input
                type="date"
                className={fieldStyles}
                value={dueOn}
                min={localToday()}
                onChange={(e) => {
                  setDueOn(e.target.value)
                  setDueFilled(false)
                }}
              />
            </span>
          </label>
            {dueFilled && <span className="mt-1 block text-xs text-ink-500">The next school day, filled in for you. You can change it.</span>}
          </div>

          {!editing && (
            <label className="flex cursor-pointer items-start gap-2.5 rounded-lg border border-ink-200 p-3 text-sm has-[:checked]:border-warning-300 has-[:checked]:bg-warning-50">
              <input type="checkbox" className="mt-0.5 size-4" checked={urgent} onChange={(e) => setUrgent(e.target.checked)} />
              <span>
                <span className="block font-medium text-ink-800">Urgent: send to families now</span>
                <span className="block text-xs text-ink-500">
                  Otherwise families get it in the evening message, the day before it is due.
                </span>
              </span>
            </label>
          )}

          <div>
            <p className="mb-1 text-sm font-medium text-ink-800">
              Photos or PDFs <span className="font-normal text-ink-500">(up to {MAX_FILES}, 5 MB each)</span>
            </p>
            {(kept.length > 0 || picked.length > 0) && (
              <ul className="mb-2 space-y-1.5">
                {kept.map((f) => (
                  <li key={f.id} className="flex items-center gap-2 rounded-lg bg-ink-50 px-3 py-2 text-sm">
                    {f.contentType === 'application/pdf' ? <FileText className="size-4 shrink-0" aria-hidden="true" /> : <ImageIcon className="size-4 shrink-0" aria-hidden="true" />}
                    <span className="min-w-0 flex-1 truncate">{f.fileName}</span>
                    <span className="text-xs text-ink-500">{showSize(f.sizeBytes)}</span>
                    <button type="button" className="rounded p-1 text-ink-500 hover:text-danger-600" aria-label={`Remove ${f.fileName}`} onClick={() => setRemoved((r) => [...r, f.id])}>
                      <X className="size-4" aria-hidden="true" />
                    </button>
                  </li>
                ))}
                {picked.map((f) => (
                  <li key={f.key} className="flex items-center gap-2 rounded-lg bg-ink-50 px-3 py-2 text-sm">
                    {f.blob.type === 'application/pdf' ? <FileText className="size-4 shrink-0" aria-hidden="true" /> : <ImageIcon className="size-4 shrink-0" aria-hidden="true" />}
                    <span className="min-w-0 flex-1 truncate">{f.name}</span>
                    <span className="text-xs text-ink-500">{showSize(f.blob.size)}</span>
                    <button type="button" className="rounded p-1 text-ink-500 hover:text-danger-600" aria-label={`Remove ${f.name}`} onClick={() => setPicked((p) => p.filter((x) => x.key !== f.key))}>
                      <X className="size-4" aria-hidden="true" />
                    </button>
                  </li>
                ))}
              </ul>
            )}
            <div className="grid grid-cols-2 gap-2">
              <Button variant="secondary" size="lg" leftIcon={<Camera className="size-4" aria-hidden="true" />} disabled={room <= 0} onClick={() => photoInput.current?.click()}>
                Take photo
              </Button>
              <Button variant="secondary" size="lg" leftIcon={<Paperclip className="size-4" aria-hidden="true" />} disabled={room <= 0} onClick={() => fileInput.current?.click()}>
                Choose file
              </Button>
            </div>
            <input
              ref={photoInput}
              type="file"
              accept="image/*"
              capture="environment"
              className="sr-only"
              tabIndex={-1}
              aria-label="Take photo"
              onChange={(e) => {
                void add(e.target.files)
                e.target.value = ''
              }}
            />
            <input
              ref={fileInput}
              type="file"
              accept={ACCEPT}
              multiple
              className="sr-only"
              tabIndex={-1}
              aria-label="Choose file"
              onChange={(e) => {
                void add(e.target.files)
                e.target.value = ''
              }}
            />
            {room > 0 && <p className="mt-1 text-xs text-ink-500">Large photos are made smaller before they are sent.</p>}
          </div>
        </div>
      )}
    </Modal>
  )
}
