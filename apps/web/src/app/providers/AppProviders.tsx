import type { PropsWithChildren } from 'react'
import { useTheme } from 'next-themes'
import { Toaster } from 'sonner'
import { AuthProvider } from '@/features/auth/context/AuthProvider'
import { QueryProvider } from './QueryProvider'
import { ThemeProvider } from './ThemeProvider'

function ThemeToaster() {
  const { resolvedTheme } = useTheme()
  return <Toaster theme={resolvedTheme === 'light' ? 'light' : 'dark'} />
}

export function AppProviders({ children }: PropsWithChildren) {
  return (
    <ThemeProvider>
      <QueryProvider>
        <AuthProvider>
          {children}
          <ThemeToaster />
        </AuthProvider>
      </QueryProvider>
    </ThemeProvider>
  )
}
