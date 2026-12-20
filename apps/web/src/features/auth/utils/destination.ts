export function loginDestination(value: unknown): string {
  return typeof value === 'string' &&
    /^\/(dashboard|jobs|applications|profile|interview-prep)(?:[?#]|$)/.test(
      value,
    )
    ? value
    : '/dashboard'
}
