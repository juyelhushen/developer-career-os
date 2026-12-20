import { z } from 'zod'

export const emailSchema = z
  .string()
  .trim()
  .min(1, 'Enter your email address.')
  .max(254, 'Email must be 254 characters or fewer.')
  .pipe(z.email('Enter a valid email address.'))

export const passwordSchema = z
  .string()
  .min(12, 'Use at least 12 characters.')
  .max(72, 'Use no more than 72 characters.')
  .refine((value) => {
    const bytes = new TextEncoder().encode(value).length
    return bytes >= 12 && bytes <= 72
  }, 'Password must be between 12 and 72 UTF-8 bytes.')
  .refine(
    (value) =>
      /[a-z]/.test(value) &&
      /[A-Z]/.test(value) &&
      /[0-9]/.test(value) &&
      /[^A-Za-z0-9]/.test(value) &&
      !/[\n\r\u0085\u2028\u2029]/.test(value),
    'Include a lowercase letter, uppercase letter, number and special character. Line breaks are not allowed.',
  )

export const loginSchema = z.object({
  email: emailSchema,
  password: z
    .string()
    .refine((value) => value.trim().length > 0, 'Enter your password.')
    .max(128, 'Password must be 128 characters or fewer.'),
})

const passwordFields = {
  password: passwordSchema,
  confirmPassword: z.string().min(1, 'Confirm your password.'),
}

export const registerSchema = z
  .object({ email: emailSchema, ...passwordFields })
  .refine((values) => values.password === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Passwords do not match.',
  })

export const resetPasswordSchema = z
  .object(passwordFields)
  .refine((values) => values.password === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Passwords do not match.',
  })

export const emailFormSchema = z.object({ email: emailSchema })

export function hasUsableToken(token: string | null): boolean {
  return token !== null && token.trim().length > 0 && token.length <= 256
}
