export function UnavailableNotice() {
  return (
    <p
      role="status"
      className="border-primary/25 bg-accent text-accent-foreground rounded-lg border px-4 py-3 text-sm leading-relaxed"
    >
      Authentication is not connected yet. Nothing was sent or changed.
    </p>
  )
}
