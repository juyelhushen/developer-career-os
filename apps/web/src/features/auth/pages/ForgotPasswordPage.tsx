import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowLeft, ArrowRight } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { forgotPassword } from '../api/auth-api'
import { authErrorMessage } from '../api/auth-errors'
import { AuthCard } from '../components/AuthCard'
import { AuthFooter } from '../components/AuthFooter'
import { AuthFormField } from '../components/AuthFormField'
import { AuthHeader } from '../components/AuthHeader'
import { AuthNotice } from '../components/AuthNotice'
import { emailFormSchema } from '../schemas/authSchemas'
import { useSingleSubmit } from '../hooks/useSingleSubmit'

export default function ForgotPasswordPage() {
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
      await forgotPassword(values)
      setComplete(true)
    } catch (error) {
      setMessage(authErrorMessage(error))
    }
  }

  const onSubmit = useSingleSubmit(handleSubmit(submit))

  return (
    <AuthCard>
      <AuthHeader
        title="Forgot your password?"
        description="Enter your email address to request a password reset."
      />
      {complete ? (
        <AuthNotice>
          If an active account exists, password reset instructions will be sent.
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
            {isSubmitting ? 'Please wait...' : 'Send reset link'}{' '}
            <ArrowRight aria-hidden="true" />
          </Button>
        </form>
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
