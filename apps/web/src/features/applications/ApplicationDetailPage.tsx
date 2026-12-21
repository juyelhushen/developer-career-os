import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { PageHeader } from '@/components/shared/PageHeader'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Label } from '@/components/ui/label'
import { useAuth } from '@/features/auth/hooks/useAuth'
import { ApiError } from '@/services/api/api-error'
import { ApplicationForm } from './ApplicationForm'
import { InterviewsSection } from './InterviewsSection'
import {
  applicationStatuses,
  archiveApplication,
  changeApplicationStatus,
  getApplication,
  getStatusHistory,
  restoreApplication,
  updateApplication,
  type Application,
  type ApplicationCreateRequest,
  type ApplicationStatus,
} from './api/applications'
import {
  applicationKeys,
  invalidateApplicationMutation,
  type ApplicationMutation,
} from './api/query-keys'

const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const display = (value: string | null) => value?.trim() || 'Not specified'
const label = (value: string | null) =>
  value?.replaceAll('_', ' ') ?? 'Not specified'
const dateTime = (value: string) => {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

function Workspace({ sessionId, id }: { sessionId: string; id: string }) {
  const client = useQueryClient()
  const navigate = useNavigate()
  const active = useRef(true)
  const busy = useRef(false)
  const [pending, setPending] = useState(false)
  const [editing, setEditing] = useState<Application | null>(null)
  const [nextStatus, setNextStatus] = useState<ApplicationStatus | ''>('')
  const [note, setNote] = useState('')
  const [confirmArchive, setConfirmArchive] = useState(false)
  const [message, setMessage] = useState('')
  const [reloadRequired, setReloadRequired] = useState(false)
  useEffect(() => {
    active.current = true
    return () => {
      active.current = false
    }
  }, [])
  const detail = useQuery({
    queryKey: applicationKeys.detail(sessionId, id),
    queryFn: ({ signal }) => getApplication(id, signal),
    gcTime: 0,
  })
  const history = useQuery({
    queryKey: applicationKeys.history(sessionId, id),
    queryFn: ({ signal }) => getStatusHistory(id, signal),
    enabled: !!detail.data,
    gcTime: 0,
  })

  async function reload() {
    if (busy.current) return
    busy.current = true
    setPending(true)
    setMessage('')
    try {
      const result = await detail.refetch({ throwOnError: true })
      if (!result.data) throw new Error('Missing application')
      await Promise.all([
        client.invalidateQueries({
          queryKey: applicationKeys.history(sessionId, id),
        }),
        client.invalidateQueries({
          queryKey: applicationKeys.lists(sessionId),
        }),
        client.invalidateQueries({
          queryKey: applicationKeys.dashboard(sessionId),
        }),
      ])
      if (!active.current) return
      setEditing(null)
      setNextStatus('')
      setNote('')
      setReloadRequired(false)
    } catch {
      if (active.current)
        setMessage('Could not reload the application. Try again.')
    } finally {
      busy.current = false
      if (active.current) setPending(false)
    }
  }

  async function perform(
    kind: 'update' | 'status' | 'archive' | 'restore',
    operation: () => Promise<unknown>,
  ) {
    if (busy.current || reloadRequired) throw new Error('Operation unavailable')
    busy.current = true
    setPending(true)
    setMessage('')
    const mutation: ApplicationMutation = { kind, applicationId: id }
    try {
      await client.cancelQueries({
        queryKey: applicationKeys.detail(sessionId, id),
        exact: true,
      })
      if (kind === 'status')
        await client.cancelQueries({
          queryKey: applicationKeys.history(sessionId, id),
          exact: true,
        })
      await operation()
      if (!active.current) return
      await invalidateApplicationMutation(client, sessionId, mutation)
      if (!active.current) return
      if (kind === 'archive') {
        toast.success('Application archived.')
        navigate('/applications')
      } else {
        setEditing(null)
        setNextStatus('')
        setNote('')
        setConfirmArchive(false)
        toast.success(
          kind === 'restore' ? 'Application restored.' : 'Application updated.',
        )
      }
    } catch (error) {
      if (!active.current) throw error
      if (error instanceof ApiError && error.status === 409) {
        setMessage(
          'This application changed. Reload the latest version before continuing.',
        )
        setReloadRequired(true)
      } else if (
        error instanceof ApiError &&
        error.details?.code === 'SAME_APPLICATION_STATUS'
      ) {
        setMessage(
          'This application already has that status. Reload to see the latest status.',
        )
        setReloadRequired(true)
      } else if (
        !(error instanceof ApiError) ||
        error.status === undefined ||
        error.status >= 500
      ) {
        setMessage(
          'The change could not be confirmed. Reload and review the latest data before retrying.',
        )
        setReloadRequired(true)
        await invalidateApplicationMutation(client, sessionId, mutation)
      } else if (kind !== 'update') {
        setMessage(
          error instanceof ApiError ? error.message : 'The request failed.',
        )
      }
      throw error
    } finally {
      busy.current = false
      if (active.current) setPending(false)
    }
  }

  async function save(values: ApplicationCreateRequest) {
    if (!editing) return
    await perform('update', () =>
      updateApplication(id, { ...values, expectedVersion: editing.version }),
    )
  }

  async function submitStatus(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (
      !detail.data ||
      !nextStatus ||
      nextStatus === detail.data.applicationStatus ||
      busy.current
    )
      return
    try {
      await perform('status', () =>
        changeApplicationStatus(id, {
          status: nextStatus,
          expectedVersion: detail.data.version,
          note: note || null,
        }),
      )
    } catch {
      // The mutation handler displays the error.
    }
  }
  async function toggleArchive(archived: boolean) {
    try {
      await perform(archived ? 'restore' : 'archive', () =>
        archived ? restoreApplication(id) : archiveApplication(id),
      )
    } catch {
      // The mutation handler displays the error.
    }
  }
  if (detail.isPending) return <p role="status">Loading application...</p>
  if (detail.isError && !detail.data)
    return (
      <div className="space-y-4">
        <PageHeader title="Application" description="Application details" />
        <p role="alert">
          {detail.error instanceof ApiError && detail.error.status === 404
            ? 'Application not found.'
            : 'Application could not be loaded.'}
        </p>
        {!(detail.error instanceof ApiError && detail.error.status === 404) && (
          <Button variant="outline" onClick={() => void detail.refetch()}>
            Try again
          </Button>
        )}
        <Button asChild variant="outline">
          <Link to="/applications">Back to applications</Link>
        </Button>
      </div>
    )
  if (!detail.data) return null
  const app = detail.data
  let safeUrl: string | null = null
  if (app.jobUrl) {
    try {
      const parsed = new URL(app.jobUrl)
      if (
        ['http:', 'https:'].includes(parsed.protocol) &&
        !parsed.username &&
        !parsed.password
      )
        safeUrl = parsed.href
    } catch {
      /* Display malformed legacy URLs as text. */
    }
  }
  const details: [string, string | null][] = [
    ['Company', app.companyName],
    ['Job title', app.jobTitle],
    ['Description', app.description],
    ['Location', app.location],
    ['Work mode', label(app.workMode)],
    ['Employment type', label(app.employmentType)],
    [
      'Minimum salary',
      app.minimumSalary === null
        ? null
        : `${app.minimumSalary} ${app.currency}`,
    ],
    [
      'Maximum salary',
      app.maximumSalary === null
        ? null
        : `${app.maximumSalary} ${app.currency}`,
    ],
    ['Currency', app.currency],
    ['Source', app.source],
    ['Posted date', app.postedDate],
    ['Applied date', app.appliedDate],
    ['Notes', app.notes],
    ['Created', dateTime(app.createdAt)],
    ['Updated', dateTime(app.updatedAt)],
  ]
  return (
    <div className="space-y-6">
      <Button asChild variant="outline">
        <Link to="/applications">Back to applications</Link>
      </Button>
      <PageHeader title={app.jobTitle} description={app.companyName} />
      {message && (
        <div role="alert" className="space-y-2">
          <p>{message}</p>
          {reloadRequired && (
            <Button
              variant="outline"
              onClick={() => void reload()}
              disabled={pending}
            >
              Reload latest
            </Button>
          )}
        </div>
      )}
      {detail.isError && (
        <p role="alert">
          The latest application could not be loaded.{' '}
          <Button variant="outline" onClick={() => void detail.refetch()}>
            Try again
          </Button>
        </p>
      )}
      <Card>
        <CardHeader>
          <CardTitle>Application details</CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          <p>
            Status: <strong>{label(app.applicationStatus)}</strong>
            {app.archivedAt && ' · Archived'}
          </p>
          {editing ? (
            <ApplicationForm
              initial={editing}
              save={save}
              cancel={() => setEditing(null)}
              blocked={reloadRequired || pending || detail.isError}
            />
          ) : (
            <>
              <dl className="grid gap-4 sm:grid-cols-2">
                {details.map(([name, value]) => (
                  <div key={name} className="min-w-0">
                    <dt className="text-muted-foreground text-xs">{name}</dt>
                    <dd className="break-words whitespace-pre-wrap">
                      {display(value)}
                    </dd>
                  </div>
                ))}
                <div className="min-w-0">
                  <dt className="text-muted-foreground text-xs">Job URL</dt>
                  <dd className="break-all">
                    {safeUrl ? (
                      <a
                        className="text-primary underline"
                        href={safeUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                      >
                        {app.jobUrl}
                      </a>
                    ) : (
                      display(app.jobUrl)
                    )}
                  </dd>
                </div>
              </dl>
              <Button
                variant="outline"
                disabled={pending || reloadRequired || detail.isError}
                onClick={() => setEditing(app)}
              >
                Edit application
              </Button>
            </>
          )}
        </CardContent>
      </Card>
      <Card>
        <CardHeader>
          <CardTitle>Change status</CardTitle>
        </CardHeader>
        <CardContent>
          <form
            className="space-y-4"
            onSubmit={(event) => void submitStatus(event)}
          >
            <div className="space-y-2">
              <Label htmlFor="next-status">New status</Label>
              <select
                id="next-status"
                disabled={!!editing}
                value={nextStatus}
                onChange={(event) =>
                  setNextStatus(event.target.value as ApplicationStatus | '')
                }
                className="border-input bg-background h-10 w-full rounded-md border px-3 text-sm"
              >
                <option value="">Select a status</option>
                {applicationStatuses
                  .filter((status) => status !== app.applicationStatus)
                  .map((status) => (
                    <option key={status} value={status}>
                      {label(status)}
                    </option>
                  ))}
              </select>
            </div>
            <div className="space-y-2">
              <Label htmlFor="status-note">History note (optional)</Label>
              <textarea
                id="status-note"
                disabled={!!editing}
                value={note}
                onChange={(event) => setNote(event.target.value)}
                maxLength={2000}
                className="border-input bg-background min-h-24 w-full rounded-md border px-3 py-2 text-sm"
              />
            </div>
            <Button
              type="submit"
              disabled={
                detail.isError ||
                !nextStatus ||
                nextStatus === app.applicationStatus ||
                !!editing ||
                pending ||
                reloadRequired
              }
            >
              Change status
            </Button>
          </form>
        </CardContent>
      </Card>
      <Card>
        <CardHeader>
          <CardTitle>Status history</CardTitle>
        </CardHeader>
        <CardContent>
          {history.isPending ? (
            <p role="status">Loading status history...</p>
          ) : history.isError ? (
            <div role="alert">
              <p>Status history could not be loaded.</p>
              <Button variant="outline" onClick={() => void history.refetch()}>
                Retry history
              </Button>
            </div>
          ) : history.data.length === 0 ? (
            <p>No status history yet.</p>
          ) : (
            <ol className="space-y-4">
              {history.data.map((entry, index) => (
                <li
                  key={`${entry.changedAt}-${index}`}
                  className="border-l pl-4"
                >
                  <p>
                    {entry.previousStatus === null
                      ? `Initially ${label(entry.newStatus)}`
                      : `${label(entry.previousStatus)} → ${label(entry.newStatus)}`}
                  </p>
                  <time
                    className="text-muted-foreground text-sm"
                    dateTime={entry.changedAt}
                  >
                    {dateTime(entry.changedAt)}
                  </time>
                  {entry.note && (
                    <p className="break-words whitespace-pre-wrap">
                      {entry.note}
                    </p>
                  )}
                </li>
              ))}
            </ol>
          )}
        </CardContent>
      </Card>
      <InterviewsSection sessionId={sessionId} applicationId={id} />
      <Card>
        <CardHeader>
          <CardTitle>Archive</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3">
          {app.archivedAt ? (
            <>
              <p>This application is archived.</p>
              <Button
                variant="outline"
                disabled={
                  !!editing || pending || reloadRequired || detail.isError
                }
                onClick={() => void toggleArchive(true)}
              >
                Restore application
              </Button>
            </>
          ) : confirmArchive ? (
            <div
              role="group"
              aria-label="Confirm archive"
              className="space-y-3"
            >
              <p>
                Archive this application? You can restore it later from its
                detail URL.
              </p>
              <div className="flex flex-wrap gap-2">
                <Button
                  disabled={
                    !!editing || pending || reloadRequired || detail.isError
                  }
                  onClick={() => void toggleArchive(false)}
                >
                  Confirm archive
                </Button>
                <Button
                  variant="outline"
                  disabled={pending}
                  onClick={() => setConfirmArchive(false)}
                >
                  Cancel
                </Button>
              </div>
            </div>
          ) : (
            <Button
              variant="outline"
              disabled={
                !!editing || pending || reloadRequired || detail.isError
              }
              onClick={() => setConfirmArchive(true)}
            >
              Archive application
            </Button>
          )}
        </CardContent>
      </Card>
    </div>
  )
}

export function ApplicationDetailPage() {
  const { applicationId } = useParams()
  const { sessionId, isAuthenticated } = useAuth()
  if (!applicationId || !uuid.test(applicationId))
    return (
      <div className="space-y-4">
        <p role="alert">Invalid application ID.</p>
        <Button asChild variant="outline">
          <Link to="/applications">Back to applications</Link>
        </Button>
      </div>
    )
  return isAuthenticated && sessionId ? (
    <Workspace
      key={`${sessionId}:${applicationId}`}
      sessionId={sessionId}
      id={applicationId}
    />
  ) : null
}
