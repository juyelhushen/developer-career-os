import { Outlet } from 'react-router'
import { AppHeader } from './AppHeader'
import { AppSidebar } from './AppSidebar'

export function AppLayout() {
  return (
    <div className="bg-background min-h-screen">
      <a
        href="#main-content"
        className="bg-primary text-primary-foreground sr-only rounded-md px-4 py-2 focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-[60]"
      >
        Skip to content
      </a>
      <aside className="fixed inset-y-0 left-0 hidden w-64 border-r lg:block">
        <AppSidebar />
      </aside>
      <div className="min-w-0 lg:pl-64">
        <AppHeader />
        <main
          id="main-content"
          tabIndex={-1}
          className="mx-auto max-w-[1500px] px-4 py-8 outline-none sm:px-7 sm:py-10 xl:px-12"
        >
          <Outlet />
        </main>
      </div>
    </div>
  )
}
