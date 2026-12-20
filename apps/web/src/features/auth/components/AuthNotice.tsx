import type { ReactNode } from 'react'

export function AuthNotice({
  children,
  error = false,
}: {
  children: ReactNode
  error?: boolean
}) {
  return (
    <p
      role={error ? 'alert' : 'status'}
      className={
        error
          ? 'border-destructive/40 bg-destructive/10 text-foreground rounded-lg border p-4 text-sm leading-relaxed'
          : 'border-primary/25 bg-accent text-accent-foreground rounded-lg border px-4 py-3 text-sm leading-relaxed'
      }
    >
      {children}
    </p>
  )
}
