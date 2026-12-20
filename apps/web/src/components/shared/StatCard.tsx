import type { LucideIcon } from 'lucide-react'
import { Card, CardContent } from '@/components/ui/card'

export function StatCard({
  title,
  value,
  detail,
  icon: Icon,
}: {
  title: string
  value: string
  detail: string
  icon: LucideIcon
}) {
  return (
    <Card className="gap-0 py-0 shadow-none">
      <CardContent className="p-5">
        <div className="flex items-center justify-between gap-3">
          <p className="text-muted-foreground text-sm font-medium">{title}</p>
          <span className="bg-background text-primary flex size-9 items-center justify-center rounded-lg border">
            <Icon className="size-4" aria-hidden="true" />
          </span>
        </div>
        <p className="mt-5 text-3xl font-semibold tracking-tight">{value}</p>
        <p className="text-muted-foreground mt-1 text-xs">{detail}</p>
      </CardContent>
    </Card>
  )
}
