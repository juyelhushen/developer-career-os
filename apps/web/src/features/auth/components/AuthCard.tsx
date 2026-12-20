import type { PropsWithChildren } from 'react'
import { Card, CardContent } from '@/components/ui/card'

export function AuthCard({ children }: PropsWithChildren) {
  return (
    <Card className="border-border/80 bg-card/95 gap-0 rounded-2xl py-0 shadow-2xl shadow-black/5">
      <CardContent className="p-6 sm:p-9">{children}</CardContent>
    </Card>
  )
}
