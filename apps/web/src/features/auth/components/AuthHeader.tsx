export function AuthHeader({
  title,
  description,
}: {
  title: string
  description: string
}) {
  return (
    <div className="mb-8">
      <p className="text-primary mb-3 text-xs font-semibold tracking-[0.16em] uppercase">
        NextRole account
      </p>
      <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">
        {title}
      </h1>
      <p className="text-muted-foreground mt-3 text-sm leading-6">
        {description}
      </p>
    </div>
  )
}
