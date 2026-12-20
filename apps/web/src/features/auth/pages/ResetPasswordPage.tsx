import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowLeft, ArrowRight } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useSearchParams } from 'react-router'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { resetPassword } from '../api/auth-api'
import { authErrorMessage } from '../api/auth-errors'
import { AuthCard } from '../components/AuthCard'
import { AuthFooter } from '../components/AuthFooter'
import { AuthFormField } from '../components/AuthFormField'
import { AuthHeader } from '../components/AuthHeader'
import { PasswordInput } from '../components/PasswordInput'
import { AuthNotice } from '../components/AuthNotice'
import { hasUsableToken, resetPasswordSchema } from '../schemas/authSchemas'
import { useSingleSubmit } from '../hooks/useSingleSubmit'

export default function ResetPasswordPage() {
  const [params, setParams] = useSearchParams()
  const token = params.get('token')
  const hasToken = hasUsableToken(token)
  const [message, setMessage] = useState('')
  const [complete, setComplete] = useState(false)
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<z.infer<typeof resetPasswordSchema>>({
    resolver: zodResolver(resetPasswordSchema),
    defaultValues: { password: '', confirmPassword: '' },
  })

  async function submit(values: z.infer<typeof resetPasswordSchema>) {
    if (!token || !hasToken) return
    setMessage('')
    try {
      await resetPassword({ token, newPassword: values.password })
      reset()
      setComplete(true)
      const next = new URLSearchParams(params)
      next.delete('token')
      setParams(next, { replace: true })
    } catch (error) {
      setMessage(authErrorMessage(error))
    }
  }

  const onSubmit = useSingleSubmit(handleSubmit(submit))

  return (
    <AuthCard>
      <AuthHeader
        title="Choose a new password"
        description="Create a secure password for your NextRole account."
      />
      {complete ? (
        <AuthNotice>Password has been reset. You can now sign in.</AuthNotice>
      ) : (
        <>
          {!hasToken && (
            <p
              role="alert"
              className="border-destructive/40 bg-destructive/10 text-foreground mb-5 rounded-lg border p-4 text-sm"
            >
              This reset link is missing a usable token.{' '}
              <Link
                className="text-primary font-semibold hover:underline"
                to="/forgot-password"
              >
                Request another link
              </Link>
              .
            </p>
          )}
          <form noValidate onSubmit={onSubmit} className="space-y-5">
            <AuthFormField
              id="password"
              label="New password"
              error={errors.password?.message}
              hint="12–72 characters and UTF-8 bytes; include uppercase, lowercase, a number and a special character."
            >
              <PasswordInput
                id="password"
                aria-label="New password"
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
              label="Confirm new password"
              error={errors.confirmPassword?.message}
            >
              <PasswordInput
                id="confirmPassword"
                aria-label="Confirm new password"
                autoComplete="new-password"
                aria-invalid={!!errors.confirmPassword}
                aria-describedby={
                  errors.confirmPassword ? 'confirmPassword-error' : undefined
                }
                {...register('confirmPassword')}
              />
            </AuthFormField>
            {message && <AuthNotice error>{message}</AuthNotice>}
            <Button
              type="submit"
              className="h-11 w-full"
              disabled={!hasToken || isSubmitting}
            >
              {isSubmitting ? 'Please wait...' : 'Reset password'}{' '}
              <ArrowRight aria-hidden="true" />
            </Button>
          </form>
        </>
      )}
      <AuthFooter>
        <Link
          to="/login"
          className="text-primary inline-flex items-center gap-2 font-semibold hover:underline"
        >
          <ArrowLeft className="size-4" aria-hidden="true" /> Back to sign in
        </Link>
      </AuthFooter>
    </AuthCard>
  )
}
