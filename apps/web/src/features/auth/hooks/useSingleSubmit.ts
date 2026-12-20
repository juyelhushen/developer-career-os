import { useRef, type FormEvent } from 'react'

export function useSingleSubmit(
  handler: (event: FormEvent<HTMLFormElement>) => Promise<void>,
) {
  const pending = useRef(false)
  return async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (pending.current) return
    pending.current = true
    try {
      await handler(event)
    } finally {
      pending.current = false
    }
  }
}
