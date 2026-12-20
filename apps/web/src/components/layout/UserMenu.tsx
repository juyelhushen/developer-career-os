import { ChevronDown, UserRound } from 'lucide-react'
import { DropdownMenu } from 'radix-ui'
import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { useAuth } from '@/features/auth/hooks/useAuth'

export function UserMenu() {
  const { logout, logoutAll } = useAuth()
  return (
    <DropdownMenu.Root>
      <DropdownMenu.Trigger asChild>
        <Button
          variant="ghost"
          className="h-10 gap-2 px-2"
          aria-label="Account menu"
        >
          <span className="border-primary/25 bg-accent text-accent-foreground flex size-8 items-center justify-center rounded-full border">
            <UserRound className="size-4" aria-hidden="true" />
          </span>
          <span className="hidden text-sm font-medium sm:inline">
            Your account
          </span>
          <ChevronDown
            className="text-muted-foreground size-4"
            aria-hidden="true"
          />
        </Button>
      </DropdownMenu.Trigger>
      <DropdownMenu.Portal>
        <DropdownMenu.Content
          align="end"
          sideOffset={8}
          className="bg-popover text-popover-foreground z-50 min-w-48 rounded-xl border p-1.5 shadow-xl"
        >
          <DropdownMenu.Label className="text-muted-foreground px-3 py-2 text-xs font-medium">
            Your workspace
          </DropdownMenu.Label>
          <DropdownMenu.Item asChild>
            <Link
              to="/profile"
              className="focus:bg-accent focus:text-accent-foreground flex cursor-pointer items-center gap-2 rounded-md px-3 py-2 text-sm outline-none"
            >
              <UserRound className="size-4" aria-hidden="true" />
              Career Profile
            </Link>
          </DropdownMenu.Item>
          <DropdownMenu.Item
            onSelect={() => {
              void logout()
            }}
            className="focus:bg-accent focus:text-accent-foreground flex cursor-pointer rounded-md px-3 py-2 text-sm outline-none"
          >
            Sign out
          </DropdownMenu.Item>
          <DropdownMenu.Item
            onSelect={() => {
              void logoutAll()
            }}
            className="focus:bg-accent focus:text-accent-foreground flex cursor-pointer rounded-md px-3 py-2 text-sm outline-none"
          >
            Sign out all devices
          </DropdownMenu.Item>
        </DropdownMenu.Content>
      </DropdownMenu.Portal>
    </DropdownMenu.Root>
  )
}
