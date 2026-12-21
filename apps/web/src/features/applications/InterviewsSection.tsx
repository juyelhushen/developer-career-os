import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { ApiError } from '@/services/api/api-error'
import { InterviewForm } from './InterviewForm'
import {
  createInterview,
  deleteInterview,
  listInterviews,
  updateInterview,
  type Interview,
  type InterviewCreateRequest,
} from './api/applications'
import {
  applicationKeys,
  invalidateApplicationMutation,
} from './api/query-keys'

export function InterviewsSection({
  sessionId,
  applicationId,
}: {
  sessionId: string
  applicationId: string
}) {
  const client = useQueryClient()
  const active = useRef(true)
  const busy = useRef(false)
  const [pending, setPending] = useState(false)
  const [form, setForm] = useState<'create' | Interview | null>(null)
  const [deleting, setDeleting] = useState<string | null>(null)
  const [message, setMessage] = useState('')
  const [reloadRequired, setReloadRequired] = useState(false)
  useEffect(() => {
    active.current = true
    return () => {
      active.current = false
    }
  }, [])
  const interviews = useQuery({
    queryKey: applicationKeys.interviews(sessionId, applicationId),
    queryFn: ({ signal }) => listInterviews(applicationId, signal),
    gcTime: 0,
  })
  const mutation = { kind: 'interview' as const, applicationId }

  async function reload() {
    if (busy.current) return
    busy.current = true
    setPending(true)
    try {
      await interviews.refetch({ throwOnError: true })
      await client.invalidateQueries({
        queryKey: applicationKeys.upcomingRoot(sessionId),
      })
      if (active.current) {
        setForm(null)
        setDeleting(null)
        setMessage('')
        setReloadRequired(false)
      }
    } catch {
      if (active.current) setMessage('Could not reload interviews. Try again.')
    } finally {
      busy.current = false
      if (active.current) setPending(false)
    }
  }
  async function perform(operation: () => Promise<unknown>, success: string) {
    if (busy.current || reloadRequired) throw new Error('Operation unavailable')
    busy.current = true
    setPending(true)
    setMessage('')
    try {
      await client.cancelQueries({
        queryKey: applicationKeys.interviews(sessionId, applicationId),
        exact: true,
      })
      if (!active.current) return
      await operation()
      await invalidateApplicationMutation(client, sessionId, mutation)
      if (active.current) {
        setForm(null)
        setDeleting(null)
        toast.success(success)
      }
    } catch (error) {
      if (active.current) {
        if (error instanceof ApiError && error.status === 409) {
          setMessage(
            'This interview changed. Reload the latest interviews before retrying.',
          )
          setReloadRequired(true)
        } else if (
          !(error instanceof ApiError) ||
          error.status === undefined ||
          error.status >= 500
        ) {
          setMessage(
            'The change could not be confirmed. Reload interviews before retrying.',
          )
          setReloadRequired(true)
        } else {
          setMessage(error.message)
        }
        toast.error('Interview change failed.')
      }
      if (
        !(error instanceof ApiError) ||
        error.status === undefined ||
        error.status >= 500
      ) {
        await invalidateApplicationMutation(client, sessionId, mutation)
      }
      throw error
    } finally {
      busy.current = false
      if (active.current) setPending(false)
    }
  }
  async function save(payload: InterviewCreateRequest) {
    if (!form) return
    await perform(
      () =>
        form === 'create'
          ? createInterview(applicationId, payload)
          : updateInterview(applicationId, form.id, {
              ...payload,
              expectedVersion: form.version,
            }),
      form === 'create' ? 'Interview added.' : 'Interview updated.',
    )
  }
  async function remove(id: string) {
    try {
      await perform(
        () => deleteInterview(applicationId, id),
        'Interview deleted.',
      )
    } catch {
      /* Error is displayed by perform. */
    }
  }
  return (
    <section aria-labelledby="interviews-title">
      <Card>
        <CardHeader>
          <CardTitle id="interviews-title">Interviews</CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          <p className="text-muted-foreground text-sm">
            Interview times use your local time zone.
          </p>
          <Button asChild variant="outline">
            <Link to="/applications/upcoming-interviews">
              View upcoming interviews
            </Link>
          </Button>
          {message && (
            <div role="alert" className="space-y-2">
              <p>{message}</p>
              {reloadRequired && (
                <Button
                  variant="outline"
                  onClick={() => void reload()}
                  disabled={pending}
                >
                  Reload interviews
                </Button>
              )}
            </div>
          )}
          {interviews.isPending ? (
            <p role="status">Loading interviews...</p>
          ) : interviews.isError ? (
            <div role="alert">
              <p>Interviews could not be loaded.</p>
              <Button
                variant="outline"
                onClick={() => void interviews.refetch()}
              >
                Retry interviews
              </Button>
            </div>
          ) : interviews.data.length === 0 ? (
            <p>No interviews yet.</p>
          ) : (
            <ul className="space-y-4">
              {interviews.data.map((interview) => (
                <li
                  key={interview.id}
                  className="space-y-2 rounded-md border p-4"
                >
                  <h3 className="font-semibold break-words">
                    {interview.roundName}
                  </h3>
                  <p>
                    {interview.interviewType.replaceAll('_', ' ')} ·{' '}
                    {interview.status}
                  </p>
                  <p>
                    {interview.scheduledAt
                      ? new Date(interview.scheduledAt).toLocaleString()
                      : 'Not scheduled'}
                  </p>
                  <p>
                    Interviewer: {interview.interviewerName || 'Not specified'}
                  </p>
                  {interview.outcome && (
                    <p className="break-words">Outcome: {interview.outcome}</p>
                  )}
                  {deleting === interview.id ? (
                    <div
                      role="group"
                      aria-label={`Confirm deletion of ${interview.roundName}`}
                      className="space-y-2"
                    >
                      <p>Delete this interview?</p>
                      <div className="flex flex-wrap gap-2">
                        <Button
                          disabled={pending || reloadRequired}
                          onClick={() => void remove(interview.id)}
                        >
                          Confirm delete
                        </Button>
                        <Button
                          variant="outline"
                          disabled={pending}
                          onClick={() => setDeleting(null)}
                        >
                          Cancel deletion
                        </Button>
                      </div>
                    </div>
                  ) : (
                    <div className="flex flex-wrap gap-2">
                      <Button
                        variant="outline"
                        disabled={
                          pending || reloadRequired || !!form || !!deleting
                        }
                        onClick={() => setForm(interview)}
                        aria-label={`Edit ${interview.roundName}`}
                      >
                        Edit
                      </Button>
                      <Button
                        variant="outline"
                        disabled={
                          pending || reloadRequired || !!form || !!deleting
                        }
                        onClick={() => setDeleting(interview.id)}
                        aria-label={`Delete ${interview.roundName}`}
                      >
                        Delete
                      </Button>
                    </div>
                  )}
                </li>
              ))}
            </ul>
          )}
          {form ? (
            <InterviewForm
              key={form === 'create' ? 'create' : `${form.id}:${form.version}`}
              initial={form === 'create' ? undefined : form}
              save={save}
              cancel={() => setForm(null)}
              blocked={pending || reloadRequired || interviews.isError}
            />
          ) : (
            <Button
              disabled={
                pending ||
                reloadRequired ||
                interviews.isPending ||
                interviews.isError ||
                !!deleting
              }
              onClick={() => setForm('create')}
            >
              Add interview
            </Button>
          )}
        </CardContent>
      </Card>
    </section>
  )
}
