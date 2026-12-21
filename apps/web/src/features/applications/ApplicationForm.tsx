import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useSingleSubmit } from '@/features/auth/hooks/useSingleSubmit'
import {
  employmentTypes,
  workModes,
} from '@/features/dashboard/api/career-profile'
import { ApiError } from '@/services/api/api-error'
import type { Application, ApplicationCreateRequest } from './api/applications'

const salary = z
  .string()
  .refine(
    (value) => value === '' || /^\d{1,12}(\.\d{1,2})?$/.test(value),
    'Enter a nonnegative amount with up to 12 digits and 2 decimal places.',
  )
const schema = z
  .object({
    companyName: z.string().trim().min(1, 'Company is required.').max(150),
    jobTitle: z.string().trim().min(1, 'Job title is required.').max(150),
    description: z.string().max(20000),
    jobUrl: z
      .string()
      .max(2048)
      .refine((value) => {
        if (!value.trim()) return true
        try {
          const url = new URL(value.trim())
          return (
            ['http:', 'https:'].includes(url.protocol) &&
            !!url.hostname &&
            !url.username &&
            !url.password
          )
        } catch {
          return false
        }
      }, 'Enter an absolute HTTP(S) URL without credentials.'),
    location: z.string().max(120),
    workMode: z.union([z.literal(''), z.enum(workModes)]),
    employmentType: z.union([z.literal(''), z.enum(employmentTypes)]),
    minimumSalary: salary,
    maximumSalary: salary,
    currency: z
      .string()
      .regex(/^[A-Z]{3}$/, 'Use three uppercase currency letters.'),
    source: z.string().max(200),
    postedDate: z.union([z.literal(''), z.iso.date()]),
    appliedDate: z.union([z.literal(''), z.iso.date()]),
    notes: z.string().max(10000),
  })
  .refine(
    (values) =>
      !values.minimumSalary ||
      !values.maximumSalary ||
      Number(values.maximumSalary) >= Number(values.minimumSalary),
    {
      path: ['maximumSalary'],
      message: 'Maximum salary must be at least the minimum.',
    },
  )

type Values = z.infer<typeof schema>
const defaults: Values = {
  companyName: '',
  jobTitle: '',
  description: '',
  jobUrl: '',
  location: '',
  workMode: '',
  employmentType: '',
  minimumSalary: '',
  maximumSalary: '',
  currency: 'INR',
  source: '',
  postedDate: '',
  appliedDate: '',
  notes: '',
}
const fields: {
  name: keyof Values
  label: string
  kind?: 'textarea' | 'date' | 'select'
  options?: readonly string[]
}[] = [
  { name: 'companyName', label: 'Company' },
  { name: 'jobTitle', label: 'Job title' },
  { name: 'description', label: 'Job description', kind: 'textarea' },
  { name: 'jobUrl', label: 'Job URL' },
  { name: 'location', label: 'Location' },
  { name: 'workMode', label: 'Work mode', kind: 'select', options: workModes },
  {
    name: 'employmentType',
    label: 'Employment type',
    kind: 'select',
    options: employmentTypes,
  },
  { name: 'minimumSalary', label: 'Minimum salary' },
  { name: 'maximumSalary', label: 'Maximum salary' },
  { name: 'currency', label: 'Currency' },
  { name: 'source', label: 'Source' },
  { name: 'postedDate', label: 'Posted date', kind: 'date' },
  { name: 'appliedDate', label: 'Applied date', kind: 'date' },
  { name: 'notes', label: 'Notes', kind: 'textarea' },
]

export function ApplicationForm({
  save,
  cancel,
  initial,
  blocked = false,
}: {
  save: (payload: ApplicationCreateRequest) => Promise<void>
  cancel: () => void
  initial?: Application
  blocked?: boolean
}) {
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting, dirtyFields },
  } = useForm<Values>({
    defaultValues: initial
      ? {
          companyName: initial.companyName,
          jobTitle: initial.jobTitle,
          description: initial.description ?? '',
          jobUrl: initial.jobUrl ?? '',
          location: initial.location ?? '',
          workMode: initial.workMode ?? '',
          employmentType: initial.employmentType ?? '',
          minimumSalary: initial.minimumSalary?.toString() ?? '',
          maximumSalary: initial.maximumSalary?.toString() ?? '',
          currency: initial.currency,
          source: initial.source ?? '',
          postedDate: initial.postedDate ?? '',
          appliedDate: initial.appliedDate ?? '',
          notes: initial.notes ?? '',
        }
      : defaults,
    resolver: zodResolver(schema),
  })
  const submit = useSingleSubmit(
    handleSubmit(async (values) => {
      const payload: ApplicationCreateRequest = {
        ...values,
        workMode: values.workMode || null,
        employmentType: values.employmentType || null,
        minimumSalary:
          values.minimumSalary === '' ? null : Number(values.minimumSalary),
        maximumSalary:
          values.maximumSalary === '' ? null : Number(values.maximumSalary),
        postedDate: values.postedDate || null,
        appliedDate: values.appliedDate || null,
        jobUrl: values.jobUrl.trim() || null,
      }
      if (initial) {
        for (const field of fields) {
          if (!dirtyFields[field.name]) {
            Object.assign(payload, { [field.name]: initial[field.name] })
          }
        }
      }
      try {
        await save(payload)
      } catch (error) {
        if (error instanceof ApiError && error.status === 400) {
          for (const issue of error.details?.errors ?? []) {
            if (
              issue.field &&
              fields.some((field) => field.name === issue.field)
            ) {
              setError(issue.field as keyof Values, { message: issue.message })
            }
          }
          setError('root', {
            message:
              error.details?.message ?? 'Please check the form and try again.',
          })
        } else if (error instanceof ApiError && error.status === 409) {
          setError('root', {
            message:
              'This application changed. Reload the latest version before saving.',
          })
        } else if (
          error instanceof ApiError &&
          error.status &&
          error.status < 500
        ) {
          setError('root', { message: error.message })
        } else {
          setError('root', {
            message: initial
              ? 'Save could not be confirmed. Reload and review the latest data before trying again.'
              : 'Save could not be confirmed. Review the latest list before trying again.',
          })
        }
      }
    }),
  )

  return (
    <form onSubmit={submit} noValidate className="space-y-5">
      <div className="grid gap-4 sm:grid-cols-2">
        {fields.map((field) => {
          const id = `application-${field.name}`
          const message = errors[field.name]?.message
          const props = {
            id,
            ...register(field.name),
            'aria-invalid': !!message,
            'aria-describedby': message ? `${id}-error` : undefined,
          }
          return (
            <div
              key={field.name}
              className={
                field.kind === 'textarea'
                  ? 'space-y-2 sm:col-span-2'
                  : 'space-y-2'
              }
            >
              <Label htmlFor={id}>
                {field.label}
                {['companyName', 'jobTitle', 'currency'].includes(field.name)
                  ? ' *'
                  : ''}
              </Label>
              {field.kind === 'textarea' ? (
                <textarea
                  {...props}
                  className="border-input bg-background min-h-24 w-full rounded-md border px-3 py-2 text-sm"
                />
              ) : field.kind === 'select' ? (
                <select
                  {...props}
                  className="border-input bg-background h-10 w-full rounded-md border px-3 text-sm"
                >
                  <option value="">Not specified</option>
                  {field.options?.map((option) => (
                    <option key={option} value={option}>
                      {option.replaceAll('_', ' ')}
                    </option>
                  ))}
                </select>
              ) : (
                <Input
                  {...props}
                  type={field.kind === 'date' ? 'date' : 'text'}
                  inputMode={
                    field.name.includes('Salary') ? 'decimal' : undefined
                  }
                />
              )}
              {message && (
                <p
                  id={`${id}-error`}
                  role="alert"
                  className="text-destructive text-sm"
                >
                  {message}
                </p>
              )}
            </div>
          )
        })}
      </div>
      {errors.root?.message && (
        <p role="alert" className="text-destructive text-sm">
          {errors.root.message}
        </p>
      )}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" disabled={isSubmitting || blocked}>
          {isSubmitting ? 'Saving...' : 'Save application'}
        </Button>
        <Button
          type="button"
          variant="outline"
          onClick={cancel}
          disabled={isSubmitting}
        >
          Cancel
        </Button>
      </div>
    </form>
  )
}
