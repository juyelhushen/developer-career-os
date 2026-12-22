import { lazy, Suspense } from 'react'
import {
  Link,
  Navigate,
  Outlet,
  Route,
  Routes,
  useLocation,
} from 'react-router'
import { AppLayout } from '@/components/layout/AppLayout'
import { EmptyState } from '@/components/shared/EmptyState'
import { PageHeader } from '@/components/shared/PageHeader'
import { Button } from '@/components/ui/button'
import { DashboardPage } from '@/features/dashboard/DashboardPage'
import { CareerProfilePage } from '@/features/career-profile/CareerProfilePage'
import { ApplicationsPage } from '@/features/applications/ApplicationsPage'
import { ApplicationDetailPage } from '@/features/applications/ApplicationDetailPage'
import { UpcomingInterviewsPage } from '@/features/applications/UpcomingInterviewsPage'
import { ResumeLibraryPage } from '@/features/resumes/ResumeLibraryPage'
import { AuthLayout } from '@/features/auth/components/AuthLayout'
import { useAuth } from '@/features/auth/hooks/useAuth'
import { loginDestination } from '@/features/auth/utils/destination'
import { navigation } from './navigation'

const LoginPage = lazy(() => import('@/features/auth/pages/LoginPage'))
const RegisterPage = lazy(() => import('@/features/auth/pages/RegisterPage'))
const VerifyEmailPage = lazy(
  () => import('@/features/auth/pages/VerifyEmailPage'),
)
const ForgotPasswordPage = lazy(
  () => import('@/features/auth/pages/ForgotPasswordPage'),
)
const ResetPasswordPage = lazy(
  () => import('@/features/auth/pages/ResetPasswordPage'),
)

const descriptions: Record<string, string> = {
  '/jobs': 'Find opportunities that align with your skills and ambitions.',
  '/profile': 'Bring your experience, skills and career goals together.',
  '/interview-prep':
    'Prepare for the conversations that move your career forward.',
}

function PlaceholderPage({ path }: { path: string }) {
  const item = navigation.find((entry) => entry.path === path)
  if (!item) throw new Error(`Unknown workspace route: ${path}`)
  const description = descriptions[path]
  if (!description) throw new Error(`Missing workspace description: ${path}`)

  return (
    <>
      <PageHeader
        eyebrow="Your workspace"
        title={item.title}
        description={description}
      />
      <EmptyState
        icon={item.icon}
        title={`${item.title} is on the way`}
        description="This space is being prepared for a future release. No data or functionality is available here yet."
      />
    </>
  )
}

function NotFoundPage() {
  return (
    <div className="flex min-h-[65vh] flex-col items-center justify-center gap-5 text-center">
      <p className="text-primary text-sm font-semibold tracking-widest uppercase">
        404
      </p>
      <h1 className="text-3xl font-semibold tracking-tight">Page not found</h1>
      <p className="text-muted-foreground">
        The page you are looking for does not exist.
      </p>
      <Button asChild>
        <Link to="/dashboard">Back to dashboard</Link>
      </Button>
    </div>
  )
}

function RequireAuth() {
  const { isAuthenticated } = useAuth()
  const location = useLocation()
  return isAuthenticated ? (
    <Outlet />
  ) : (
    <Navigate
      to="/login"
      replace
      state={{ from: location.pathname + location.search + location.hash }}
    />
  )
}

function GuestOnly() {
  const { isAuthenticated } = useAuth()
  const location = useLocation()
  return isAuthenticated ? (
    <Navigate to={loginDestination(location.state?.from)} replace />
  ) : (
    <Outlet />
  )
}

export function AppRouter() {
  const { status, retrySession, abandonRecovery } = useAuth()
  if (status === 'INITIALIZING' || status === 'LOGGING_OUT') {
    return (
      <p role="status" className="p-8">
        Checking your session...
      </p>
    )
  }
  if (status === 'RECOVERY_ERROR') {
    return (
      <main className="mx-auto max-w-lg space-y-4 p-8">
        <h1 className="text-xl font-semibold">
          Unable to restore your session
        </h1>
        <p role="alert">
          The server could not confirm your session. No protected content is
          available. If a refresh was interrupted, retrying may require you to
          sign in again.
        </p>
        <div className="flex gap-3">
          <Button onClick={retrySession}>Try again</Button>
          <Button variant="outline" onClick={abandonRecovery}>
            Continue to sign in
          </Button>
        </div>
      </main>
    )
  }
  return (
    <Routes>
      <Route element={<AuthLayout />}>
        <Route element={<GuestOnly />}>
          <Route
            path="/login"
            element={
              <Suspense fallback={<p role="status">Loading page...</p>}>
                <LoginPage />
              </Suspense>
            }
          />
          <Route
            path="/register"
            element={
              <Suspense fallback={<p role="status">Loading page...</p>}>
                <RegisterPage />
              </Suspense>
            }
          />
        </Route>
        <Route
          path="/verify-email"
          element={
            <Suspense fallback={<p role="status">Loading page...</p>}>
              <VerifyEmailPage />
            </Suspense>
          }
        />
        <Route
          path="/forgot-password"
          element={
            <Suspense fallback={<p role="status">Loading page...</p>}>
              <ForgotPasswordPage />
            </Suspense>
          }
        />
        <Route
          path="/reset-password"
          element={
            <Suspense fallback={<p role="status">Loading page...</p>}>
              <ResetPasswordPage />
            </Suspense>
          }
        />
      </Route>
      <Route element={<RequireAuth />}>
        <Route element={<AppLayout />}>
          <Route index element={<Navigate to="/dashboard" replace />} />
          <Route path="/dashboard" element={<DashboardPage />} />
          <Route path="/profile" element={<CareerProfilePage />} />
          <Route path="/applications" element={<ApplicationsPage />} />
          <Route path="/resumes" element={<ResumeLibraryPage />} />
          <Route
            path="/applications/upcoming-interviews"
            element={<UpcomingInterviewsPage />}
          />
          <Route
            path="/applications/:applicationId"
            element={<ApplicationDetailPage />}
          />
          {navigation
            .slice(1)
            .filter(
              ({ path }) =>
                path !== '/profile' &&
                path !== '/applications' &&
                path !== '/resumes',
            )
            .map(({ path }) => (
              <Route
                key={path}
                path={path}
                element={<PlaceholderPage path={path} />}
              />
            ))}
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Route>
    </Routes>
  )
}
