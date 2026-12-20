import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowRight } from 'lucide-react'
import { useRef, useState, type FormEvent } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useLocation, useNavigate } from 'react-router'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { login } from '../api/auth-api'
import { loginErrorMessage } from '../api/auth-errors'
import { AuthCard } from '../components/AuthCard'
import { AuthFooter } from '../components/AuthFooter'
import { AuthFormField } from '../components/AuthFormField'
import { AuthHeader } from '../components/AuthHeader'
import { AuthNotice } from '../components/AuthNotice'
import { PasswordInput } from '../components/PasswordInput'
import { useAuth } from '../hooks/useAuth'
import { loginSchema } from '../schemas/authSchemas'
import { loginDestination } from '../utils/destination'

export default function LoginPage() {
  const [message, setMessage] = useState('')
  const submitting = useRef(false)
  const navigate = useNavigate()
  const location = useLocation()
  const { establishSession, notice } = useAuth()
  const {
    register,
    handleSubmit,
    resetField,
    formState: { errors, isSubmitting },
  } = useForm<z.infer<typeof loginSchema>>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  })

  async function submit(values: z.infer<typeof loginSchema>) {
    setMessage('')
    try {
      const response = await login(values)
      resetField('password')
      establishSession(response.data)
      navigate(loginDestination(location.state?.from), { replace: true })
    } catch (error) {
      setMessage(loginErrorMessage(error))
    } finally {
      resetField('password')
    }
  }

  async function handleFormSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (submitting.current) return
    submitting.current = true
    try {
      await handleSubmit(submit)(event)
    } finally {
      submitting.current = false
    }
  }

  return (
    <AuthCard>
      <AuthHeader
        title="Welcome back"
        description="Sign in to pick up where you left off."
      />
      <form noValidate onSubmit={handleFormSubmit} className="space-y-5">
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
        >
          <PasswordInput
            id="password"
            aria-label="Password"
            autoComplete="current-password"
            aria-invalid={!!errors.password}
            aria-describedby={errors.password ? 'password-error' : undefined}
            {...register('password')}
          />
        </AuthFormField>
        <div className="flex justify-end">
          <Link
            to="/forgot-password"
            className="text-primary focus-visible:ring-ring rounded text-sm font-medium outline-none hover:underline focus-visible:ring-2"
          >
            Forgot password?
          </Link>
        </div>
        {(message || notice) && (
          <AuthNotice error>{message || notice}</AuthNotice>
        )}
        <Button type="submit" className="h-11 w-full" disabled={isSubmitting}>
          {isSubmitting ? 'Please wait...' : 'Sign in'}{' '}
          <ArrowRight aria-hidden="true" />
        </Button>
      </form>
      <AuthFooter>
        New to NextRole?{' '}
        <Link
          to="/register"
          className="text-primary font-semibold hover:underline"
        >
          Create an account
        </Link>
      </AuthFooter>
    </AuthCard>
  )
}
