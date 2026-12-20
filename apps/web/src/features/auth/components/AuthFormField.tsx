import type { ReactNode } from 'react'
import { Label } from '@/components/ui/label'

export function AuthFormField({
  id,
  label,
  error,
  hint,
  children,
}: {
  id: string
  label: string
  error?: string | undefined
  hint?: string
  children: ReactNode
}) {
  return (
    <div className="space-y-2">
      <Label htmlFor={id}>{label}</Label>
      {children}
      {hint && (
        <p
          id={`${id}-hint`}
          className="text-muted-foreground text-xs leading-relaxed"
        >
          {hint}
        </p>
      )}
      {error && (
        <p
          id={`${id}-error`}
          role="alert"
          className="text-destructive text-xs leading-relaxed"
        >
          {error}
        </p>
      )}
    </div>
  )
}
