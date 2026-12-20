import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowLeft, ArrowRight, MailCheck } from 'lucide-react'
import { useRef, useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useSearchParams } from 'react-router'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { resendVerification, verifyEmail } from '../api/auth-api'
import { authErrorMessage } from '../api/auth-errors'
import { AuthCard } from '../components/AuthCard'
import { AuthFooter } from '../components/AuthFooter'
import { AuthFormField } from '../components/AuthFormField'
import { AuthHeader } from '../components/AuthHeader'
import { AuthNotice } from '../components/AuthNotice'
import { emailFormSchema, hasUsableToken } from '../schemas/authSchemas'
import { useSingleSubmit } from '../hooks/useSingleSubmit'

function ResendVerificationForm() {
  const [message, setMessage] = useState('')
  const [complete, setComplete] = useState(false)
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<z.infer<typeof emailFormSchema>>({
    resolver: zodResolver(emailFormSchema),
    defaultValues: { email: '' },
  })

  async function submit(values: z.infer<typeof emailFormSchema>) {
    setMessage('')
    try {
      await resendVerification(values)
      setComplete(true)
    } catch (error) {
      setMessage(authErrorMessage(error))
    }
  }

  const onSubmit = useSingleSubmit(handleSubmit(submit))

  return (
    <>
      <AuthHeader
        title="Resend verification"
        description="Enter your email address to request a new verification link."
      />
      {complete ? (
        <AuthNotice>
          If the account requires verification, instructions will be sent.
        </AuthNotice>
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
          {message && <AuthNotice error>{message}</AuthNotice>}
          <Button type="submit" className="h-11 w-full" disabled={isSubmitting}>
            {isSubmitting ? 'Please wait...' : 'Resend verification'}{' '}
            <ArrowRight aria-hidden="true" />
          </Button>
        </form>
      )}
    </>
  )
}

export default function VerifyEmailPage() {
  const [params, setParams] = useSearchParams()
  const token = params.get('token')
  const hasToken = hasUsableToken(token)
  const isResend = params.get('resend') === '1'
  const [message, setMessage] = useState('')
  const [complete, setComplete] = useState(false)
  const [pending, setPending] = useState(false)
  const inFlight = useRef(false)

  async function submitVerification() {
    if (!token || !hasToken || inFlight.current) return
    inFlight.current = true
    setPending(true)
    setMessage('')
    try {
      await verifyEmail({ token })
      setComplete(true)
      const next = new URLSearchParams(params)
      next.delete('token')
      setParams(next, { replace: true })
    } catch (error) {
      setMessage(authErrorMessage(error))
    } finally {
      inFlight.current = false
      setPending(false)
    }
  }

  return (
    <AuthCard>
      {isResend ? (
        <ResendVerificationForm />
      ) : (
        <>
          <div className="border-primary/25 bg-accent text-accent-foreground mb-6 flex size-12 items-center justify-center rounded-xl border">
            <MailCheck className="size-6" aria-hidden="true" />
          </div>
          <AuthHeader
            title="Verify your email"
            description="Confirm your email address to continue setting up your account."
          />
          {complete ? (
            <AuthNotice>
              Email verification completed. You can now sign in.
            </AuthNotice>
          ) : hasToken ? (
            <p className="text-muted-foreground mb-5 text-sm leading-relaxed">
              Confirm your email to continue.
            </p>
          ) : (
            <p
              role="alert"
              className="border-destructive/40 bg-destructive/10 text-foreground mb-5 rounded-lg border p-4 text-sm leading-relaxed"
            >
              This link is missing a usable verification token. If your link is
              invalid or expired, request a new one.
            </p>
          )}
          {message && (
            <div className="mb-5">
              <AuthNotice error>{message}</AuthNotice>
            </div>
          )}
          {!complete && (
            <Button
              type="button"
              className="h-11 w-full"
              disabled={!hasToken || pending}
              onClick={submitVerification}
            >
              {pending ? 'Verifying...' : 'Verify email'}{' '}
              <ArrowRight aria-hidden="true" />
            </Button>
          )}
          {!complete && (
            <p className="text-muted-foreground mt-5 text-center text-sm">
              Need a new link?{' '}
              <Link
                to="/verify-email?resend=1"
                className="text-primary font-semibold hover:underline"
              >
                Resend verification
              </Link>
            </p>
          )}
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
