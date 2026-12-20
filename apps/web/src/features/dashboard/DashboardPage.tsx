import {
  ArrowRight,
  BriefcaseBusiness,
  CheckCircle2,
  CircleDot,
  ClipboardList,
  FileText,
  MessagesSquare,
  Sparkles,
  TrendingUp,
} from 'lucide-react'
import { Link } from 'react-router'
import { PageHeader } from '@/components/shared/PageHeader'
import { StatCard } from '@/components/shared/StatCard'
import { Button } from '@/components/ui/button'
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'

const stats = [
  {
    title: 'Applications',
    value: '12',
    detail: 'Example applications tracked',
    icon: ClipboardList,
  },
  {
    title: 'In progress',
    value: '4',
    detail: 'Example active opportunities',
    icon: TrendingUp,
  },
  {
    title: 'Interviews',
    value: '2',
    detail: 'Example interviews planned',
    icon: MessagesSquare,
  },
  {
    title: 'Saved jobs',
    value: '8',
    detail: 'Example roles to explore',
    icon: BriefcaseBusiness,
  },
]

const activity = [
  {
    title: 'Application moved to interview',
    detail: 'Senior Frontend Developer · Example Co.',
    time: '2 days ago',
    icon: MessagesSquare,
  },
  {
    title: 'A new role was saved',
    detail: 'Platform Engineer · Example Labs',
    time: '4 days ago',
    icon: BriefcaseBusiness,
  },
  {
    title: 'Career profile was updated',
    detail: 'Skills and experience',
    time: '1 week ago',
    icon: CheckCircle2,
  },
]

const actions = [
  {
    title: 'Complete your profile',
    detail: 'Tell your career story in one place.',
    to: '/profile',
    icon: FileText,
  },
  {
    title: 'Explore opportunities',
    detail: 'Find roles that fit your ambitions.',
    to: '/jobs',
    icon: BriefcaseBusiness,
  },
  {
    title: 'Prepare for interviews',
    detail: 'Make your next conversation count.',
    to: '/interview-prep',
    icon: MessagesSquare,
  },
]

export function DashboardPage() {
  return (
    <div className="space-y-8">
      <PageHeader
        eyebrow="Your workspace"
        title="A clearer path forward."
        description="Welcome to NextRole. Make space for the career you want to build."
        action={
          <span className="border-primary/25 bg-accent text-accent-foreground inline-flex w-fit items-center gap-2 rounded-full border px-3 py-1.5 text-xs font-medium">
            <CircleDot className="size-3.5" aria-hidden="true" /> Demo preview
          </span>
        }
      />

      <p className="border-border bg-card text-muted-foreground rounded-lg border px-4 py-3 text-xs leading-relaxed">
        This dashboard uses static demonstration data. It does not reflect your
        career or applications.
      </p>

      <section aria-labelledby="overview-title" className="space-y-4">
        <div className="flex items-end justify-between gap-3">
          <div>
            <h2
              id="overview-title"
              className="text-lg font-semibold tracking-tight"
            >
              Your overview
            </h2>
            <p className="text-muted-foreground mt-1 text-sm">
              A snapshot of what your workspace could look like.
            </p>
          </div>
          <span className="text-muted-foreground hidden text-xs sm:inline">
            Example data
          </span>
        </div>
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          {stats.map((stat) => (
            <StatCard key={stat.title} {...stat} />
          ))}
        </div>
      </section>

      <div className="grid gap-5 xl:grid-cols-[1.4fr_1fr]">
        <section aria-labelledby="progress-title">
          <Card className="border-primary/20 from-card via-card to-accent/50 h-full overflow-hidden bg-gradient-to-br shadow-none">
            <CardHeader>
              <div className="flex items-center justify-between gap-4">
                <div>
                  <p className="text-primary mb-2 text-xs font-semibold tracking-wider uppercase">
                    Career progress
                  </p>
                  <CardTitle id="progress-title" className="text-xl">
                    Build a profile that stands out.
                  </CardTitle>
                  <CardDescription className="mt-2 leading-relaxed">
                    A complete picture helps you move with confidence.
                  </CardDescription>
                </div>
                <span className="border-primary/20 bg-accent text-accent-foreground hidden size-11 shrink-0 items-center justify-center rounded-xl border sm:flex">
                  <Sparkles className="size-5" aria-hidden="true" />
                </span>
              </div>
            </CardHeader>
            <CardContent>
              <div className="flex items-end justify-between">
                <div>
                  <p className="text-sm font-medium">Profile completeness</p>
                  <p className="text-muted-foreground mt-1 text-xs">
                    Example progress
                  </p>
                </div>
                <span className="text-2xl font-semibold">65%</span>
              </div>
              <div
                role="progressbar"
                aria-label="Example profile completeness"
                aria-valuenow={65}
                aria-valuemin={0}
                aria-valuemax={100}
                className="bg-muted mt-4 h-2 overflow-hidden rounded-full"
              >
                <div className="bg-primary h-full w-[65%] rounded-full" />
              </div>
              <div className="mt-7 flex flex-wrap items-center justify-between gap-4 border-t pt-5">
                <p className="text-muted-foreground max-w-72 text-xs leading-relaxed">
                  Bring your skills, experience and goals together.
                </p>
                <Button asChild variant="outline" size="sm">
                  <Link to="/profile">
                    View profile <ArrowRight aria-hidden="true" />
                  </Link>
                </Button>
              </div>
            </CardContent>
          </Card>
        </section>

        <section aria-labelledby="actions-title">
          <Card className="h-full shadow-none">
            <CardHeader>
              <CardTitle id="actions-title" className="text-lg">
                Recommended actions
              </CardTitle>
              <CardDescription>
                Small steps towards your next move.
              </CardDescription>
            </CardHeader>
            <CardContent className="space-y-1">
              {actions.map(({ title, detail, to, icon: Icon }) => (
                <Link
                  key={to}
                  to={to}
                  className="group hover:bg-muted focus-visible:ring-ring flex items-center gap-3 rounded-lg p-2 transition-colors outline-none focus-visible:ring-2"
                >
                  <span className="bg-background text-primary flex size-10 shrink-0 items-center justify-center rounded-lg border">
                    <Icon className="size-4" aria-hidden="true" />
                  </span>
                  <span className="min-w-0 flex-1">
                    <span className="block text-sm font-medium">{title}</span>
                    <span className="text-muted-foreground mt-1 block text-xs">
                      {detail}
                    </span>
                  </span>
                  <ArrowRight
                    className="text-muted-foreground size-4 shrink-0 transition-transform group-hover:translate-x-1"
                    aria-hidden="true"
                  />
                </Link>
              ))}
            </CardContent>
          </Card>
        </section>
      </div>

      <section aria-labelledby="activity-title">
        <Card className="shadow-none">
          <CardHeader className="flex flex-row items-start justify-between gap-4">
            <div>
              <CardTitle id="activity-title" className="text-lg">
                Recent activity
              </CardTitle>
              <CardDescription className="mt-1">
                An example of how your journey will appear here.
              </CardDescription>
            </div>
            <span className="bg-muted text-muted-foreground rounded-full border px-2.5 py-1 text-xs">
              Example
            </span>
          </CardHeader>
          <CardContent>
            <ul className="divide-y">
              {activity.map(({ title, detail, time, icon: Icon }) => (
                <li
                  key={title}
                  className="flex items-start gap-3 py-4 first:pt-0 last:pb-0"
                >
                  <span className="bg-accent text-accent-foreground flex size-9 shrink-0 items-center justify-center rounded-full">
                    <Icon className="size-4" aria-hidden="true" />
                  </span>
                  <div className="min-w-0 flex-1">
                    <p className="text-sm font-medium">{title}</p>
                    <p className="text-muted-foreground mt-1 text-xs">
                      {detail}
                    </p>
                  </div>
                  <span className="text-muted-foreground shrink-0 text-xs">
                    {time}
                  </span>
                </li>
              ))}
            </ul>
          </CardContent>
        </Card>
      </section>
    </div>
  )
}
