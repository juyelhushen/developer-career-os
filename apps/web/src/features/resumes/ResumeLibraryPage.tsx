import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { PageHeader } from '@/components/shared/PageHeader'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useAuth } from '@/features/auth/hooks/useAuth'
import { ApiError } from '@/services/api/api-error'
import {
  archiveResume,
  createResume,
  getResume,
  listResumes,
  renameResume,
  restoreResume,
  type Resume,
} from './api/resumes'

const listKey = (session: string) => ['resumes', session, 'list'] as const
const detailKey = (session: string, id: string) =>
  ['resumes', session, 'detail', id] as const

function ActiveVersion({
  resume,
  session,
}: {
  resume: Resume
  session: string
}) {
  const query = useQuery({
    queryKey: detailKey(session, resume.id),
    queryFn: ({ signal }) => getResume(resume.id, signal),
    enabled: !!resume.activeVersionId,
    gcTime: 0,
  })
  if (!resume.activeVersionId) return <p>None selected</p>
  if (query.isPending) return <p role="status">Loading active version...</p>
  if (query.isError) {
    return (
      <div>
        <p role="alert">Active version could not be loaded.</p>
        <Button variant="outline" onClick={() => void query.refetch()}>
          Retry active version for {resume.title}
        </Button>
      </div>
    )
  }
  const version = query.data.versions.find(
    (item) => item.id === resume.activeVersionId,
  )
  return version ? (
    <p>
      Version {version.versionNumber} · {version.status.replaceAll('_', ' ')}
    </p>
  ) : (
    <p>Active version details unavailable. Refresh the list to check again.</p>
  )
}

type FormState = { kind: 'create' } | { kind: 'rename'; resume: Resume }
function Workspace({ session }: { session: string }) {
  const client = useQueryClient()
  const active = useRef(true)
  const busy = useRef(false)
  const [working, setWorking] = useState(false)
  const [page, setPage] = useState(0)
  const [form, setForm] = useState<FormState | null>(null)
  const [title, setTitle] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [uncertainCreate, setUncertainCreate] = useState(false)
  const [staleRename, setStaleRename] = useState(false)
  const [showArchived, setShowArchived] = useState(false)
  const [uncertainArchive, setUncertainArchive] = useState<Resume[]>([])
  useEffect(() => {
    active.current = true
    return () => {
      active.current = false
    }
  }, [])
  const query = useQuery({
    queryKey: [...listKey(session), { page, archived: showArchived }],
    queryFn: ({ signal }) => listResumes(page, showArchived, signal),
    gcTime: 0,
  })

  async function refresh(id?: string) {
    await Promise.all([
      client.invalidateQueries({ queryKey: listKey(session) }),
      ...(id
        ? [client.invalidateQueries({ queryKey: detailKey(session, id) })]
        : []),
    ])
  }

  function openForm(next: FormState) {
    setForm(next)
    setTitle(next.kind === 'rename' ? next.resume.title : '')
    setError('')
    setNotice('')
    setUncertainCreate(false)
    setStaleRename(false)
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!form || busy.current || uncertainCreate || staleRename) return
    const trimmed = title.trim()
    if (!trimmed || trimmed.length > 150) {
      setError('Enter a title of 1 to 150 characters.')
      return
    }
    busy.current = true
    setWorking(true)
    setError('')
    try {
      if (form.kind === 'create') await createResume(trimmed)
      else await renameResume(form.resume.id, trimmed, form.resume.version)
      if (!active.current) return
      setForm(null)
      setPage(0)
      setNotice(form.kind === 'create' ? 'Resume created.' : 'Resume renamed.')
      await refresh(form.kind === 'rename' ? form.resume.id : undefined)
    } catch (failure) {
      if (!active.current) return
      if (
        failure instanceof ApiError &&
        failure.status === 409 &&
        form.kind === 'rename'
      ) {
        setStaleRename(true)
        setError(
          'This resume changed. Cancel and reload the latest list before renaming.',
        )
        await refresh(form.kind === 'rename' ? form.resume.id : undefined)
      } else if (
        failure instanceof ApiError &&
        failure.status &&
        failure.status < 500
      ) {
        setError(failure.message)
      } else {
        setError(
          'The save could not be confirmed. Refresh and review the list before trying again.',
        )
        if (form.kind === 'create') setUncertainCreate(true)
        else setForm(null)
        await refresh(form.kind === 'rename' ? form.resume.id : undefined)
        if (form.kind === 'rename')
          setNotice(
            'The rename could not be confirmed. Review the refreshed list before retrying.',
          )
      }
    } finally {
      busy.current = false
      if (active.current) setWorking(false)
    }
  }

  async function changeArchive(resume: Resume, restore: boolean) {
    if (busy.current) return
    busy.current = true
    setWorking(true)
    setNotice('')
    try {
      if (restore) await restoreResume(resume.id)
      else await archiveResume(resume.id)
      if (!active.current) return
      setUncertainArchive((items) =>
        items.filter((item) => item.id !== resume.id),
      )
      setPage(0)
      setNotice(restore ? 'Resume restored.' : 'Resume archived.')
      await refresh(resume.id)
    } catch (failure) {
      if (!active.current) return
      if (
        !(failure instanceof ApiError) ||
        !failure.status ||
        failure.status >= 500
      ) {
        setUncertainArchive((items) => [
          ...items.filter((item) => item.id !== resume.id),
          resume,
        ])
        setNotice(
          'The archive or restore could not be confirmed. Check its status before trying again.',
        )
      } else {
        setNotice(
          `The resume could not be ${restore ? 'restored' : 'archived'}. ${failure.message}`,
        )
      }
      await refresh(resume.id)
    } finally {
      busy.current = false
      if (active.current) setWorking(false)
    }
  }

  async function checkStatus(resume: Resume) {
    if (busy.current) return
    busy.current = true
    setWorking(true)
    try {
      const detail = await getResume(resume.id)
      if (!active.current) return
      setUncertainArchive((items) =>
        items.filter((item) => item.id !== resume.id),
      )
      setNotice(
        detail.resume.archivedAt
          ? 'Resume is archived.'
          : 'Resume is not archived.',
      )
      await refresh(resume.id)
    } catch {
      if (active.current)
        setNotice('Could not check the resume status. Try again.')
    } finally {
      busy.current = false
      if (active.current) setWorking(false)
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Your workspace"
        title="Resume Library"
        description="Organize your resume entries in one place."
      />
      <div className="flex flex-wrap items-center gap-3">
        <Button
          disabled={working || !!form}
          onClick={() => openForm({ kind: 'create' })}
        >
          Create resume
        </Button>
        <Button
          variant="outline"
          disabled
          aria-describedby="upload-unavailable"
        >
          Upload resume
        </Button>
        <p id="upload-unavailable" className="text-muted-foreground text-sm">
          Secure upload is not available yet.
        </p>
      </div>
      {notice && <p role="status">{notice}</p>}
      {form && (
        <Card>
          <CardHeader>
            <CardTitle>
              {form.kind === 'create' ? 'Create resume' : 'Rename resume'}
            </CardTitle>
          </CardHeader>
          <CardContent>
            <form onSubmit={submit} className="max-w-lg space-y-3">
              <Label htmlFor="resume-title">Resume title</Label>
              <Input
                id="resume-title"
                value={title}
                maxLength={150}
                onChange={(event) => setTitle(event.target.value)}
                aria-invalid={!!error}
                aria-describedby={error ? 'resume-form-error' : undefined}
                disabled={working}
              />
              {error && (
                <p id="resume-form-error" role="alert">
                  {error}
                </p>
              )}
              <div className="flex gap-2">
                <Button
                  type="submit"
                  disabled={working || uncertainCreate || staleRename}
                >
                  {working ? 'Saving...' : 'Save resume'}
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  disabled={working}
                  onClick={() => {
                    setForm(null)
                    setError('')
                  }}
                >
                  Cancel
                </Button>
              </div>
              {uncertainCreate && (
                <p className="text-muted-foreground text-sm">
                  Cancel and review the list before creating another entry; the
                  original request may have succeeded.
                </p>
              )}
            </form>
          </CardContent>
        </Card>
      )}
      {uncertainArchive.length > 0 && (
        <Card>
          <CardHeader>
            <CardTitle>Unconfirmed changes</CardTitle>
          </CardHeader>
          <CardContent className="space-y-3">
            <p className="text-muted-foreground text-sm">
              Check the current status before trying an unconfirmed change
              again.
            </p>
            <ul className="space-y-3">
              {uncertainArchive.map((resume) => (
                <li
                  key={resume.id}
                  className="flex flex-wrap items-center gap-3"
                >
                  <span className="break-all">{resume.title}</span>
                  <Button
                    variant="outline"
                    disabled={working}
                    onClick={() => void checkStatus(resume)}
                  >
                    Check status for {resume.title}
                  </Button>
                </li>
              ))}
            </ul>
          </CardContent>
        </Card>
      )}
      <Card>
        <CardHeader>
          <CardTitle>Resumes</CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          <div className="max-w-xs space-y-2">
            <Label htmlFor="resume-status">Resume status</Label>
            <select
              id="resume-status"
              className="border-input bg-background h-10 w-full rounded-md border px-3 text-sm"
              value={showArchived ? 'archived' : 'active'}
              disabled={working || !!form}
              onChange={(event) => {
                setShowArchived(event.target.value === 'archived')
                setPage(0)
              }}
            >
              <option value="active">Active</option>
              <option value="archived">Archived</option>
            </select>
          </div>
          {query.isPending ? (
            <p role="status">Loading resumes...</p>
          ) : query.isError ? (
            <div role="alert" className="space-y-3">
              <p>Resumes could not be loaded.</p>
              <Button variant="outline" onClick={() => void query.refetch()}>
                Try again
              </Button>
            </div>
          ) : (
            <>
              <p className="text-muted-foreground text-sm">
                {query.data.totalElements}{' '}
                {query.data.totalElements === 1 ? 'resume' : 'resumes'}
              </p>
              {query.data.items.length === 0 ? (
                <p>
                  {page > 0
                    ? 'No resumes on this page. Go to the previous page.'
                    : showArchived
                      ? 'No archived resumes.'
                      : 'No resumes yet. Create an entry to get started.'}
                </p>
              ) : (
                <ul className="space-y-3">
                  {query.data.items.map((resume) => (
                    <li
                      key={resume.id}
                      className="space-y-4 rounded-lg border p-4"
                    >
                      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
                        <div className="min-w-0">
                          <span className="text-muted-foreground block text-xs">
                            Title
                          </span>
                          <p className="font-medium break-words">
                            {resume.title}
                          </p>
                        </div>
                        <div>
                          <span className="text-muted-foreground block text-xs">
                            Status
                          </span>
                          <p>{resume.archivedAt ? 'Archived' : 'Active'}</p>
                        </div>
                        <div>
                          <span className="text-muted-foreground block text-xs">
                            Created
                          </span>
                          <time dateTime={resume.createdAt}>
                            {new Date(resume.createdAt).toLocaleDateString()}
                          </time>
                        </div>
                        <div>
                          <span className="text-muted-foreground block text-xs">
                            Active version
                          </span>
                          <ActiveVersion resume={resume} session={session} />
                        </div>
                      </div>
                      <div className="flex flex-wrap gap-2">
                        <Button
                          variant="outline"
                          disabled={working || !!form}
                          onClick={() => openForm({ kind: 'rename', resume })}
                        >
                          Rename {resume.title}
                        </Button>
                        <Button
                          variant="outline"
                          disabled={
                            working ||
                            !!form ||
                            uncertainArchive.some(
                              (item) => item.id === resume.id,
                            )
                          }
                          onClick={() =>
                            void changeArchive(resume, !!resume.archivedAt)
                          }
                        >
                          {resume.archivedAt ? 'Restore' : 'Archive'}{' '}
                          {resume.title}
                        </Button>
                      </div>
                    </li>
                  ))}
                </ul>
              )}
              {(query.data.totalPages > 1 || page > 0) && (
                <nav
                  aria-label="Resume pagination"
                  className="flex flex-wrap items-center gap-3"
                >
                  <Button
                    variant="outline"
                    disabled={page === 0 || query.isFetching}
                    onClick={() => setPage((value) => value - 1)}
                  >
                    Previous
                  </Button>
                  <span className="text-sm">
                    Page {page + 1} of {Math.max(query.data.totalPages, 1)}
                  </span>
                  <Button
                    variant="outline"
                    disabled={
                      page + 1 >= query.data.totalPages || query.isFetching
                    }
                    onClick={() => setPage((value) => value + 1)}
                  >
                    Next
                  </Button>
                </nav>
              )}
            </>
          )}
        </CardContent>
      </Card>
    </div>
  )
}

export function ResumeLibraryPage() {
  const { sessionId, isAuthenticated } = useAuth()
  return isAuthenticated && sessionId ? (
    <Workspace key={sessionId} session={sessionId} />
  ) : null
}
