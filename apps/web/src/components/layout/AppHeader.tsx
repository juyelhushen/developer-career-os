import { Bell, Menu, Search, X } from 'lucide-react'
import { Dialog } from 'radix-ui'
import { useEffect, useState } from 'react'
import { useLocation } from 'react-router'
import { navigation } from '@/app/router/navigation'
import { Button } from '@/components/ui/button'
import { AppSidebar } from './AppSidebar'
import { ThemeToggle } from './ThemeToggle'
import { UserMenu } from './UserMenu'

export function AppHeader() {
  const [menuOpen, setMenuOpen] = useState(false)
  const { pathname } = useLocation()
  const title =
    navigation.find((item) => item.path === pathname)?.title ?? 'Page not found'

  useEffect(() => {
    if (typeof window.matchMedia !== 'function') return
    const desktop = window.matchMedia('(min-width: 64rem)')
    const closeOnDesktop = (event: MediaQueryListEvent) => {
      if (event.matches) setMenuOpen(false)
    }
    desktop.addEventListener('change', closeOnDesktop)
    return () => desktop.removeEventListener('change', closeOnDesktop)
  }, [])

  return (
    <header className="bg-background/95 sticky top-0 z-30 flex h-16 items-center gap-3 border-b px-4 backdrop-blur sm:px-7">
      <Dialog.Root open={menuOpen} onOpenChange={setMenuOpen}>
        <Dialog.Trigger asChild>
          <Button
            variant="ghost"
            size="icon"
            className="lg:hidden"
            aria-label="Open navigation"
          >
            <Menu aria-hidden="true" />
          </Button>
        </Dialog.Trigger>
        <Dialog.Portal>
          <Dialog.Overlay className="fixed inset-0 z-40 bg-black/60 lg:hidden" />
          <Dialog.Content className="fixed inset-y-0 left-0 z-50 w-[min(20rem,85vw)] shadow-2xl outline-none lg:hidden">
            <Dialog.Title className="sr-only">Navigation menu</Dialog.Title>
            <Dialog.Description className="sr-only">
              Navigate to a NextRole workspace page.
            </Dialog.Description>
            <Dialog.Close asChild>
              <Button
                variant="ghost"
                size="icon"
                className="absolute top-6 right-3 z-10"
                aria-label="Close navigation"
              >
                <X aria-hidden="true" />
              </Button>
            </Dialog.Close>
            <AppSidebar onNavigate={() => setMenuOpen(false)} />
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>

      <div className="min-w-0 text-sm">
        <span className="text-muted-foreground hidden sm:inline">
          Workspace <span className="text-border mx-2">/</span>
        </span>
        <span className="font-medium">{title}</span>
      </div>
      <div className="ml-auto flex items-center gap-1 sm:gap-2">
        <div
          aria-label="Search coming soon"
          className="bg-card text-muted-foreground hidden h-9 w-48 items-center gap-2 rounded-lg border px-3 text-sm xl:flex"
        >
          <Search className="size-4" aria-hidden="true" />
          <span>Search coming soon</span>
        </div>
        <ThemeToggle />
        <Button
          variant="ghost"
          size="icon"
          disabled
          aria-label="Notifications coming soon"
          title="Notifications coming soon"
        >
          <Bell aria-hidden="true" />
        </Button>
        <span
          className="bg-border mx-1 hidden h-6 w-px sm:block"
          aria-hidden="true"
        />
        <UserMenu />
      </div>
    </header>
  )
}
