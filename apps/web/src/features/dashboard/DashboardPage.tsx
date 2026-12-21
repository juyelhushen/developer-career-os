import { useQuery } from '@tanstack/react-query'
import { ArrowRight, CheckCircle2, Circle, Sparkles } from 'lucide-react'
import { Link } from 'react-router'
import { PageHeader } from '@/components/shared/PageHeader'
import { Button } from '@/components/ui/button'
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { useAuth } from '@/features/auth/hooks/useAuth'
import { careerProfileKey, getCareerProfile } from './api/career-profile'
import { profileCompletion } from './profile-completion'

function ProfileAction() {
  return (
    <div className="mt-6 space-y-3 border-t pt-5">
      <Button asChild variant="outline" size="sm">
        <Link to="/profile">
          Manage profile <ArrowRight aria-hidden="true" />
        </Link>
      </Button>
    </div>
  )
}

export function DashboardPage() {
  const { sessionId, isAuthenticated } = useAuth()
  const profile = useQuery({
    queryKey: careerProfileKey(sessionId),
    queryFn: ({ signal }) => getCareerProfile(signal),
    enabled: isAuthenticated && !!sessionId,
    gcTime: 0,
  })

  const data = profile.data
  const completion = data ? profileCompletion(data) : null

  return (
    <div className="space-y-8">
      <PageHeader
        eyebrow="Your workspace"
        title={
          data?.fullName.trim()
            ? `Welcome, ${data.fullName.trim()}.`
            : 'A clearer path forward.'
        }
        description="Welcome to NextRole. Make space for the career you want to build."
      />

      <div className="grid gap-5 xl:grid-cols-[1.4fr_1fr]">
        <section aria-labelledby="profile-title">
          <Card className="border-primary/20 from-card via-card to-accent/50 h-full bg-gradient-to-br shadow-none">
            <CardHeader>
              <div className="flex items-start justify-between gap-4">
                <div>
                  <p className="text-primary mb-2 text-xs font-semibold tracking-wider uppercase">
                    Career progress
                  </p>
                  <CardTitle id="profile-title" className="text-xl">
                    Your career profile
                  </CardTitle>
                  <CardDescription className="mt-2 leading-relaxed">
                    Bring your skills, experience and goals together.
                  </CardDescription>
                </div>
                <Sparkles
                  className="text-primary hidden size-5 shrink-0 sm:block"
                  aria-hidden="true"
                />
              </div>
            </CardHeader>
            <CardContent>
              {profile.isPending ? (
                <div
                  role="status"
                  aria-label="Loading career profile"
                  className="space-y-4"
                >
                  <span className="sr-only">Loading career profile...</span>
                  <div className="bg-muted h-6 w-40 rounded" />
                  <div className="bg-muted h-2 w-full rounded" />
                  <div className="bg-muted h-16 w-full rounded" />
                </div>
              ) : profile.isError ? (
                <div role="alert" className="space-y-4">
                  <p className="text-sm">
                    Your career profile could not be loaded.
                  </p>
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={() => void profile.refetch()}
                  >
                    Try again
                  </Button>
                </div>
              ) : completion ? (
                <>
                  <div className="flex items-end justify-between gap-4">
                    <div>
                      <p className="text-sm font-medium">Profile completion</p>
                      <p className="text-muted-foreground mt-1 text-xs">
                        {completion.completed} of {completion.sections.length}{' '}
                        equally weighted sections complete
                      </p>
                    </div>
                    <span className="text-2xl font-semibold">
                      {completion.percentage}%
                    </span>
                  </div>
                  <div
                    role="progressbar"
                    aria-label="Profile completion"
                    aria-valuenow={completion.percentage}
                    aria-valuemin={0}
                    aria-valuemax={100}
                    className="bg-muted mt-4 h-2 overflow-hidden rounded-full"
                  >
                    <div
                      className="bg-primary h-full rounded-full"
                      style={{ width: `${completion.percentage}%` }}
                    />
                  </div>
                  <ul
                    className="mt-5 grid gap-3 sm:grid-cols-2"
                    aria-label="Profile sections"
                  >
                    {completion.sections.map((section) => (
                      <li
                        key={section.label}
                        className="flex items-start gap-2 text-sm"
                      >
                        {section.complete ? (
                          <CheckCircle2
                            className="text-primary mt-0.5 size-4 shrink-0"
                            aria-hidden="true"
                          />
                        ) : (
                          <Circle
                            className="text-muted-foreground mt-0.5 size-4 shrink-0"
                            aria-hidden="true"
                          />
                        )}
                        <span>
                          <span className="font-medium">{section.label}</span>
                          <span className="text-muted-foreground block text-xs">
                            {section.complete ? 'Complete' : 'Missing'} ·{' '}
                            {section.description}
                          </span>
                        </span>
                      </li>
                    ))}
                  </ul>
                  <ProfileAction />
                </>
              ) : (
                <>
                  <p className="text-sm font-medium">
                    Your career profile has not been created yet.
                  </p>
                  <p className="text-muted-foreground mt-2 text-sm">
                    Start by adding your name and email, then build out your
                    skills and experience.
                  </p>
                  <ProfileAction />
                </>
              )}
            </CardContent>
          </Card>
        </section>

        <section aria-labelledby="applications-title">
          <Card className="h-full shadow-none">
            <CardHeader>
              <CardTitle id="applications-title" className="text-lg">
                Application tracking
              </CardTitle>
              <CardDescription>Keep track of your job search.</CardDescription>
            </CardHeader>
            <CardContent>
              <p className="text-muted-foreground text-sm leading-relaxed">
                Track applications and prepare for upcoming interviews.
              </p>
              <Button asChild variant="outline" size="sm" className="mt-4">
                <Link to="/applications/upcoming-interviews">
                  View upcoming interviews
                </Link>
              </Button>
            </CardContent>
          </Card>
        </section>
      </div>

      <section aria-labelledby="activity-title">
        <Card className="shadow-none">
          <CardHeader>
            <CardTitle id="activity-title" className="text-lg">
              Recent activity
            </CardTitle>
            <CardDescription>Your career journey at a glance.</CardDescription>
          </CardHeader>
          <CardContent>
            <p className="text-muted-foreground text-sm leading-relaxed">
              Activity history is not available yet. Updates will appear here
              when the feature is ready.
            </p>
          </CardContent>
        </Card>
      </section>
    </div>
  )
}
