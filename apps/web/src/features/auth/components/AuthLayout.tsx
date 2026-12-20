import { ArrowUpRight, Layers3, Sparkles } from 'lucide-react'
import { Link, Outlet } from 'react-router'
import { ThemeToggle } from '@/components/layout/ThemeToggle'

export function AuthLayout() {
  return (
    <div className="bg-background relative min-h-screen overflow-hidden">
      <div
        aria-hidden="true"
        className="bg-primary/10 pointer-events-none absolute -top-56 right-0 size-[38rem] rounded-full blur-[120px]"
      />
      <header className="relative mx-auto flex max-w-[1500px] items-center justify-between px-6 py-6 sm:px-10">
        <Link
          to="/"
          className="focus-visible:ring-ring inline-flex items-center gap-3 rounded-md outline-none focus-visible:ring-2"
        >
          <span className="bg-primary text-primary-foreground flex size-9 items-center justify-center rounded-xl">
            <Layers3 className="size-5" aria-hidden="true" />
          </span>
          <span className="text-lg font-semibold tracking-tight">
            NextRole<span className="text-primary">.</span>
          </span>
        </Link>
        <ThemeToggle />
      </header>
      <main className="relative mx-auto grid min-h-[calc(100vh-7rem)] max-w-6xl items-center gap-12 px-6 pt-8 pb-16 lg:grid-cols-2 lg:gap-24">
        <div className="hidden max-w-xl lg:block">
          <div className="border-primary/25 bg-accent text-accent-foreground mb-8 inline-flex items-center gap-2 rounded-full border px-3 py-1.5 text-xs font-medium">
            <Sparkles className="size-3.5" aria-hidden="true" /> Your next
            chapter starts here
          </div>
          <h2 className="text-5xl leading-[1.12] font-semibold tracking-tight xl:text-6xl">
            Build a career that{' '}
            <span className="text-primary">moves with you.</span>
          </h2>
          <p className="text-muted-foreground mt-6 max-w-md text-base leading-7">
            A more intentional way to organize your journey, find opportunities,
            and prepare for what comes next.
          </p>
          <div className="text-muted-foreground mt-12 flex items-center gap-3 border-t pt-6 text-sm">
            <ArrowUpRight className="text-primary size-4" aria-hidden="true" />
            Made for the people who build what&apos;s next.
          </div>
        </div>
        <div className="mx-auto w-full max-w-md">
          <Outlet />
        </div>
      </main>
    </div>
  )
}
