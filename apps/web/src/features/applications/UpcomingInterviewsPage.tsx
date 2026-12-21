import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { PageHeader } from '@/components/shared/PageHeader'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { useAuth } from '@/features/auth/hooks/useAuth'
import { listUpcomingInterviews } from './api/applications'
import { applicationKeys } from './api/query-keys'

function UpcomingWorkspace({ sessionId }: { sessionId: string }) {
  const [page, setPage] = useState(0)
  const params = { page, size: 20 }
  const upcoming = useQuery({
    queryKey: applicationKeys.upcoming(sessionId, params),
    queryFn: ({ signal }) => listUpcomingInterviews(params, signal),
    gcTime: 0,
  })
  return (
    <div className="space-y-6">
      <Button asChild variant="outline">
        <Link to="/dashboard">Back to dashboard</Link>
      </Button>
      <PageHeader
        title="Upcoming interviews"
        description="Your upcoming scheduled interviews, ordered by time. Times use your local time zone."
      />
      <Card>
        <CardContent className="space-y-4">
          {upcoming.isPending ? (
            <p role="status">Loading upcoming interviews...</p>
          ) : upcoming.isError ? (
            <div role="alert">
              <p>Upcoming interviews could not be loaded.</p>
              <Button variant="outline" onClick={() => void upcoming.refetch()}>
                Retry upcoming interviews
              </Button>
            </div>
          ) : upcoming.data.items.length === 0 ? (
            <p>No upcoming interviews on this page.</p>
          ) : (
            <ul className="space-y-4">
              {upcoming.data.items.map(
                ({ interview, companyName, jobTitle }) => (
                  <li
                    key={interview.id}
                    className="space-y-1 rounded-md border p-4"
                  >
                    <Link
                      className="text-primary font-semibold break-words underline"
                      to={`/applications/${encodeURIComponent(interview.applicationId)}`}
                      aria-label={`${interview.roundName} at ${companyName} for ${jobTitle}`}
                    >
                      {interview.roundName}
                    </Link>
                    <p className="break-words">
                      {companyName} · {jobTitle}
                    </p>
                    <p>{interview.interviewType.replaceAll('_', ' ')}</p>
                    <p>
                      {interview.scheduledAt
                        ? new Date(interview.scheduledAt).toLocaleString()
                        : 'Not scheduled'}
                    </p>
                  </li>
                ),
              )}
            </ul>
          )}
          {!upcoming.isPending && (
            <nav
              aria-label="Upcoming interview pages"
              className="flex flex-wrap items-center gap-3"
            >
              <Button
                variant="outline"
                disabled={page === 0 || upcoming.isFetching}
                onClick={() => setPage((value) => Math.max(0, value - 1))}
              >
                Previous
              </Button>
              <span>
                Page {page + 1}
                {upcoming.data
                  ? ` of ${Math.max(1, upcoming.data.totalPages)} · ${upcoming.data.totalElements} total`
                  : ''}
              </span>
              <Button
                variant="outline"
                disabled={
                  !upcoming.data ||
                  upcoming.isFetching ||
                  page + 1 >= upcoming.data.totalPages
                }
                onClick={() => setPage((value) => value + 1)}
              >
                Next
              </Button>
            </nav>
          )}
        </CardContent>
      </Card>
    </div>
  )
}

export function UpcomingInterviewsPage() {
  const { sessionId, isAuthenticated } = useAuth()
  return isAuthenticated && sessionId ? (
    <UpcomingWorkspace key={sessionId} sessionId={sessionId} />
  ) : null
}
