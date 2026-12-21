import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { toast } from 'sonner'
import { PageHeader } from '@/components/shared/PageHeader'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useAuth } from '@/features/auth/hooks/useAuth'
import { ApiError } from '@/services/api/api-error'
import { ApplicationForm } from './ApplicationForm'
import {
  applicationStatuses,
  createApplication,
  listApplications,
  type ApplicationCreateRequest,
  type ApplicationStatus,
} from './api/applications'
import {
  applicationKeys,
  invalidateApplicationMutation,
} from './api/query-keys'

function Workspace({ sessionId }: { sessionId: string }) {
  const client = useQueryClient()
  const active = useRef(true)
  const [formOpen, setFormOpen] = useState(false)
  const [company, setCompany] = useState('')
  const [title, setTitle] = useState('')
  const [debounced, setDebounced] = useState({ company: '', title: '' })
  const [status, setStatus] = useState<ApplicationStatus | ''>('')
  const [page, setPage] = useState(0)
  useEffect(() => {
    active.current = true
    return () => {
      active.current = false
    }
  }, [])
  useEffect(() => {
    const timer = window.setTimeout(
      () => setDebounced({ company: company.trim(), title: title.trim() }),
      350,
    )
    return () => window.clearTimeout(timer)
  }, [company, title])
  const pendingFilters =
    company.trim() !== debounced.company || title.trim() !== debounced.title
  const params = {
    page,
    size: 20,
    ...(status ? { status } : {}),
    ...(debounced.company ? { company: debounced.company } : {}),
    ...(debounced.title ? { title: debounced.title } : {}),
  }
  const query = useQuery({
    queryKey: applicationKeys.list(sessionId, params),
    queryFn: ({ signal }) => listApplications(params, signal),
    enabled: !pendingFilters,
    gcTime: 0,
  })
  const filtered = !!(status || company.trim() || title.trim())
  function clearFilters() {
    setCompany('')
    setTitle('')
    setDebounced({ company: '', title: '' })
    setStatus('')
    setPage(0)
  }
  async function save(payload: ApplicationCreateRequest) {
    try {
      await createApplication(payload)
    } catch (error) {
      if (
        active.current &&
        (!(error instanceof ApiError) ||
          error.status === undefined ||
          error.status >= 500)
      ) {
        await invalidateApplicationMutation(client, sessionId, {
          kind: 'create',
        })
      }
      throw error
    }
    if (!active.current) return
    await invalidateApplicationMutation(client, sessionId, { kind: 'create' })
    if (!active.current) return
    setFormOpen(false)
    toast.success('Application added.')
  }
  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Your workspace"
        title="My Applications"
        description="Keep your opportunities organized as you move forward."
      />
      {formOpen ? (
        <Card>
          <CardHeader>
            <CardTitle>Add application</CardTitle>
          </CardHeader>
          <CardContent>
            <ApplicationForm save={save} cancel={() => setFormOpen(false)} />
          </CardContent>
        </Card>
      ) : (
        <Button onClick={() => setFormOpen(true)}>Add application</Button>
      )}
      <Card>
        <CardHeader>
          <CardTitle>Applications</CardTitle>
        </CardHeader>
        <CardContent className="space-y-5">
          <div className="grid gap-4 sm:grid-cols-3">
            <div className="space-y-2">
              <Label htmlFor="filter-status">Status</Label>
              <select
                id="filter-status"
                value={status}
                onChange={(e) => {
                  setStatus(e.target.value as ApplicationStatus | '')
                  setPage(0)
                }}
                className="border-input bg-background h-10 w-full rounded-md border px-3 text-sm"
              >
                <option value="">All statuses</option>
                {applicationStatuses.map((value) => (
                  <option key={value} value={value}>
                    {value.replaceAll('_', ' ')}
                  </option>
                ))}
              </select>
            </div>
            <div className="space-y-2">
              <Label htmlFor="filter-company">Company name</Label>
              <Input
                id="filter-company"
                value={company}
                maxLength={150}
                onChange={(e) => {
                  setCompany(e.target.value)
                  setPage(0)
                }}
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="filter-title">Job title filter</Label>
              <Input
                id="filter-title"
                value={title}
                maxLength={150}
                onChange={(e) => {
                  setTitle(e.target.value)
                  setPage(0)
                }}
              />
            </div>
          </div>
          {pendingFilters || query.isPending ? (
            <div
              role="status"
              aria-label="Loading applications"
              className="space-y-3"
            >
              <div className="bg-muted h-5 w-32 animate-pulse rounded" />
              <div className="bg-muted h-20 animate-pulse rounded" />
            </div>
          ) : query.isError ? (
            <div role="alert" className="space-y-3">
              <p>Applications could not be loaded.</p>
              <Button variant="outline" onClick={() => void query.refetch()}>
                Try again
              </Button>
            </div>
          ) : (
            <>
              <p className="text-muted-foreground text-sm" aria-live="polite">
                {query.data.totalElements}{' '}
                {query.data.totalElements === 1
                  ? 'application'
                  : 'applications'}
              </p>
              {query.data.items.length === 0 ? (
                <div className="space-y-3 py-4">
                  <p>
                    {filtered
                      ? 'No applications match these filters.'
                      : 'No applications yet. Add one to start tracking your progress.'}
                  </p>
                  {filtered ? (
                    <Button variant="outline" onClick={clearFilters}>
                      Clear filters
                    </Button>
                  ) : (
                    !formOpen && (
                      <Button
                        variant="outline"
                        onClick={() => setFormOpen(true)}
                      >
                        Add your first application
                      </Button>
                    )
                  )}
                </div>
              ) : (
                <ul className="space-y-3">
                  {query.data.items.map((item) => (
                    <li key={item.id} className="rounded-lg border p-4">
                      <div className="grid gap-3 sm:grid-cols-3">
                        <div className="min-w-0">
                          <span className="text-muted-foreground block text-xs">
                            Company
                          </span>
                          <Link
                            className="text-primary font-medium break-words underline"
                            to={`/applications/${encodeURIComponent(item.id)}`}
                          >
                            {item.companyName}
                            <span className="sr-only">
                              {' '}
                              — {item.jobTitle} details
                            </span>
                          </Link>
                        </div>
                        <div className="min-w-0">
                          <span className="text-muted-foreground block text-xs">
                            Job title
                          </span>
                          <p className="break-words">{item.jobTitle}</p>
                        </div>
                        <div>
                          <span className="text-muted-foreground block text-xs">
                            Status
                          </span>
                          <p>{item.applicationStatus.replaceAll('_', ' ')}</p>
                        </div>
                        <div className="min-w-0">
                          <span className="text-muted-foreground block text-xs">
                            Location
                          </span>
                          <p className="break-words">
                            {item.location || 'Not specified'}
                          </p>
                        </div>
                        <div>
                          <span className="text-muted-foreground block text-xs">
                            Work mode
                          </span>
                          <p>
                            {item.workMode?.replaceAll('_', ' ') ||
                              'Not specified'}
                          </p>
                        </div>
                        <div>
                          <span className="text-muted-foreground block text-xs">
                            Last updated
                          </span>
                          <time dateTime={item.updatedAt}>
                            {new Date(item.updatedAt).toLocaleDateString()}
                          </time>
                        </div>
                      </div>
                    </li>
                  ))}
                </ul>
              )}
              {query.data.totalPages > 0 && (
                <nav
                  aria-label="Application pagination"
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
                    Page {query.data.page + 1} of {query.data.totalPages}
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

export function ApplicationsPage() {
  const { sessionId, isAuthenticated } = useAuth()
  return isAuthenticated && sessionId ? (
    <Workspace key={sessionId} sessionId={sessionId} />
  ) : null
}
