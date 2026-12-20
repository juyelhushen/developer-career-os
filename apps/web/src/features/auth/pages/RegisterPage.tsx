import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowRight } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { register as registerAccount } from '../api/auth-api'
import { authErrorMessage, registrationFieldErrors } from '../api/auth-errors'
import { AuthCard } from '../components/AuthCard'
import { AuthFooter } from '../components/AuthFooter'
import { AuthFormField } from '../components/AuthFormField'
import { AuthHeader } from '../components/AuthHeader'
import { PasswordInput } from '../components/PasswordInput'
import { AuthNotice } from '../components/AuthNotice'
import { registerSchema } from '../schemas/authSchemas'
import { useSingleSubmit } from '../hooks/useSingleSubmit'

export default function RegisterPage() {
  const [message, setMessage] = useState('')
  const [complete, setComplete] = useState(false)
  const {
    register,
    handleSubmit,
    setError,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<z.infer<typeof registerSchema>>({
    resolver: zodResolver(registerSchema),
    defaultValues: { email: '', password: '', confirmPassword: '' },
  })

  async function submit(values: z.infer<typeof registerSchema>) {
    setMessage('')
    try {
      await registerAccount({ email: values.email, password: values.password })
      reset()
      setComplete(true)
    } catch (error) {
      const fields = registrationFieldErrors(error)
      if (fields.email) setError('email', { message: fields.email })
      if (fields.password) setError('password', { message: fields.password })
      setMessage(authErrorMessage(error))
    }
  }

  const onSubmit = useSingleSubmit(handleSubmit(submit))

  return (
    <AuthCard>
      <AuthHeader
        title="Start your next chapter"
        description="Create an account to bring your career journey into focus."
      />
      {complete ? (
        <div className="space-y-5">
          <AuthNotice>
            If the address is eligible, the registration request has been
            accepted.
          </AuthNotice>
          <p className="text-muted-foreground text-sm leading-relaxed">
            Check your inbox for a verification link if instructions were sent.
          </p>
          <Link
            to="/verify-email?resend=1"
            className="text-primary text-sm font-semibold hover:underline"
          >
            Request verification instructions
          </Link>
        </div>
      ) : (
        <form noValidate onSubmit={onSubmit} className="space-y-5">
          <AuthFormField
            id="email"
            label="Email address"
            error={errors.email?.message}
          >
            <Input
              id="email"
              type="email"
              autoComplete="email"
              placeholder="you@example.com"
              className="h-11"
              aria-invalid={!!errors.email}
              aria-describedby={errors.email ? 'email-error' : undefined}
              {...register('email')}
            />
          </AuthFormField>
          <AuthFormField
            id="password"
            label="Password"
            error={errors.password?.message}
            hint="12–72 characters and UTF-8 bytes; include uppercase, lowercase, a number and a special character."
          >
            <PasswordInput
              id="password"
              aria-label="Password"
              autoComplete="new-password"
              aria-invalid={!!errors.password}
              aria-describedby={
                errors.password
                  ? 'password-hint password-error'
                  : 'password-hint'
              }
              {...register('password')}
            />
          </AuthFormField>
          <AuthFormField
            id="confirmPassword"
            label="Confirm password"
            error={errors.confirmPassword?.message}
          >
            <PasswordInput
              id="confirmPassword"
              aria-label="Confirm password"
              autoComplete="new-password"
              aria-invalid={!!errors.confirmPassword}
              aria-describedby={
                errors.confirmPassword ? 'confirmPassword-error' : undefined
              }
              {...register('confirmPassword')}
            />
          </AuthFormField>
          {message && <AuthNotice error>{message}</AuthNotice>}
          <Button type="submit" className="h-11 w-full" disabled={isSubmitting}>
            {isSubmitting ? 'Please wait...' : 'Create account'}{' '}
            <ArrowRight aria-hidden="true" />
          </Button>
        </form>
      )}
      <AuthFooter>
        Already have an account?{' '}
        <Link
          to="/login"
          className="text-primary font-semibold hover:underline"
        >
          Sign in
        </Link>
      </AuthFooter>
    </AuthCard>
  )
}
