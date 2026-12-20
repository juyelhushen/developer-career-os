import type { ReactNode } from 'react'

export function AuthFooter({ children }: { children: ReactNode }) {
  return (
    <div className="text-muted-foreground mt-7 border-t pt-6 text-center text-sm">
      {children}
    </div>
  )
}
