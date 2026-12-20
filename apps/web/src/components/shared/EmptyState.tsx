import type { LucideIcon } from 'lucide-react'
import { Card, CardContent } from '@/components/ui/card'

export function EmptyState({
  icon: Icon,
  title,
  description,
}: {
  icon: LucideIcon
  title: string
  description: string
}) {
  return (
    <Card className="mt-8 border-dashed shadow-none">
      <CardContent className="flex min-h-80 flex-col items-center justify-center px-6 text-center">
        <span className="bg-accent text-accent-foreground flex size-14 items-center justify-center rounded-2xl border">
          <Icon className="size-6" aria-hidden="true" />
        </span>
        <h2 className="mt-5 text-lg font-semibold">{title}</h2>
        <p className="text-muted-foreground mt-2 max-w-md text-sm leading-relaxed">
          {description}
        </p>
        <span className="bg-muted text-muted-foreground mt-5 rounded-full border px-3 py-1 text-xs font-medium">
          Coming soon
        </span>
      </CardContent>
    </Card>
  )
}
