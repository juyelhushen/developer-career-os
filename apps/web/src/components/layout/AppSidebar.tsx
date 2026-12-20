import { ArrowUpRight, Layers3, UserRound } from 'lucide-react'
import { Link, NavLink } from 'react-router'
import { navigation } from '@/app/router/navigation'
import { cn } from '@/lib/utils'

export function AppSidebar({ onNavigate }: { onNavigate?: () => void }) {
  return (
    <div className="bg-card flex h-full flex-col">
      <div className="px-6 pt-7 pb-10">
        <Link
          to="/dashboard"
          onClick={onNavigate}
          className="focus-visible:ring-ring inline-flex items-center gap-3 rounded-md outline-none focus-visible:ring-2"
        >
          <span className="bg-primary text-primary-foreground flex size-9 items-center justify-center rounded-xl shadow-sm">
            <Layers3 className="size-5" aria-hidden="true" />
          </span>
          <span className="text-lg font-semibold tracking-tight">
            NextRole<span className="text-primary">.</span>
          </span>
        </Link>
      </div>

      <nav aria-label="Main navigation" className="px-3">
        <p className="text-muted-foreground px-3 pb-3 text-[10px] font-semibold tracking-[0.16em] uppercase">
          Workspace
        </p>
        <ul className="space-y-1">
          {navigation.map(({ title, path, icon: Icon }) => (
            <li key={path}>
              <NavLink
                to={path}
                onClick={onNavigate}
                className={({ isActive }) =>
                  cn(
                    'text-muted-foreground hover:bg-muted hover:text-foreground focus-visible:ring-ring relative flex min-h-11 items-center gap-3 rounded-lg px-3 text-sm font-medium transition-colors outline-none focus-visible:ring-2',
                    isActive && 'bg-accent text-accent-foreground',
                  )
                }
              >
                {({ isActive }) => (
                  <>
                    {isActive && (
                      <span className="bg-primary absolute inset-y-2 left-0 w-0.5 rounded-full" />
                    )}
                    <Icon className="size-[18px] shrink-0" aria-hidden="true" />
                    {title}
                  </>
                )}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>

      <div className="mt-auto px-4 pb-5">
        <div className="bg-background/70 mb-5 rounded-xl border p-4">
          <p className="text-xs font-semibold">Make your next move</p>
          <p className="text-muted-foreground mt-2 text-xs leading-relaxed">
            A more intentional career starts here.
          </p>
          <Link
            to="/profile"
            onClick={onNavigate}
            className="text-primary focus-visible:ring-ring mt-3 inline-flex items-center gap-1 rounded text-xs font-semibold outline-none hover:underline focus-visible:ring-2"
          >
            Explore your profile{' '}
            <ArrowUpRight className="size-3" aria-hidden="true" />
          </Link>
        </div>
        <div className="flex items-center gap-3 border-t px-1 pt-5">
          <span className="bg-muted text-muted-foreground flex size-9 items-center justify-center rounded-full border">
            <UserRound className="size-4" aria-hidden="true" />
          </span>
          <div className="min-w-0">
            <p className="truncate text-sm font-medium">Your workspace</p>
            <p className="text-muted-foreground text-xs">Personal space</p>
          </div>
        </div>
      </div>
    </div>
  )
}
