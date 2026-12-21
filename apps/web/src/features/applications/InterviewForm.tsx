import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useSingleSubmit } from '@/features/auth/hooks/useSingleSubmit'
import { ApiError } from '@/services/api/api-error'
import {
  interviewStatuses,
  interviewTypes,
  type Interview,
  type InterviewCreateRequest,
} from './api/applications'

function localDateTime(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  const pad = (part: number) => String(part).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

const schema = z
  .object({
    roundName: z.string().trim().min(1, 'Round name is required.').max(150),
    interviewType: z
      .union([z.literal(''), z.enum(interviewTypes)])
      .refine(Boolean, 'Select an interview type.'),
    scheduledAt: z
      .string()
      .refine(
        (value) =>
          !value ||
          (!Number.isNaN(new Date(value).getTime()) &&
            localDateTime(new Date(value).toISOString()).slice(0, 16) ===
              value.slice(0, 16)),
        'Enter a valid local date and time.',
      ),
    status: z
      .union([z.literal(''), z.enum(interviewStatuses)])
      .refine(Boolean, 'Select a status.'),
    interviewerName: z.string().max(150),
    notes: z.string().max(10000),
    feedback: z.string().max(10000),
    outcome: z.string().max(200),
  })
  .refine((value) => value.status !== 'SCHEDULED' || !!value.scheduledAt, {
    path: ['scheduledAt'],
    message: 'A scheduled interview requires a scheduled time.',
  })

type Values = z.infer<typeof schema>
const textFields = [
  { name: 'roundName', label: 'Round name', max: 150 },
  { name: 'interviewerName', label: 'Interviewer name', max: 150 },
  { name: 'notes', label: 'Notes', max: 10000, multiline: true },
  { name: 'feedback', label: 'Feedback', max: 10000, multiline: true },
  { name: 'outcome', label: 'Outcome', max: 200 },
] as const

export function InterviewForm({
  initial,
  save,
  cancel,
  blocked,
}: {
  initial?: Interview
  save: (payload: InterviewCreateRequest) => Promise<void>
  cancel: () => void
  blocked: boolean
}) {
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, dirtyFields, isSubmitting },
  } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: {
      roundName: initial?.roundName ?? '',
      interviewType: initial?.interviewType ?? '',
      scheduledAt: initial?.scheduledAt
        ? localDateTime(initial.scheduledAt)
        : '',
      status: initial?.status ?? '',
      interviewerName: initial?.interviewerName ?? '',
      notes: initial?.notes ?? '',
      feedback: initial?.feedback ?? '',
      outcome: initial?.outcome ?? '',
    },
  })
  const submit = useSingleSubmit(
    handleSubmit(async (values) => {
      if (!values.interviewType || !values.status) return
      const payload: InterviewCreateRequest = {
        roundName: values.roundName,
        interviewType: values.interviewType,
        status: values.status,
        scheduledAt:
          initial && !dirtyFields.scheduledAt
            ? initial.scheduledAt
            : values.scheduledAt
              ? new Date(values.scheduledAt).toISOString()
              : null,
        interviewerName:
          initial && !dirtyFields.interviewerName
            ? initial.interviewerName
            : values.interviewerName || null,
        notes:
          initial && !dirtyFields.notes ? initial.notes : values.notes || null,
        feedback:
          initial && !dirtyFields.feedback
            ? initial.feedback
            : values.feedback || null,
        outcome:
          initial && !dirtyFields.outcome
            ? initial.outcome
            : values.outcome || null,
      }
      try {
        await save(payload)
      } catch (error) {
        if (error instanceof ApiError && error.status === 400) {
          for (const issue of error.details?.errors ?? []) {
            if (
              issue.field &&
              [
                'roundName',
                'interviewType',
                'scheduledAt',
                'status',
                'interviewerName',
                'notes',
                'feedback',
                'outcome',
              ].includes(issue.field)
            ) {
              setError(issue.field as keyof Values, { message: issue.message })
            }
          }
        }
      }
    }),
  )
  const fieldProps = (name: keyof Values) => ({
    id: `interview-${name}`,
    ...register(name),
    'aria-invalid': !!errors[name],
    'aria-describedby': errors[name] ? `interview-${name}-error` : undefined,
  })
  const errorFor = (name: keyof Values) =>
    errors[name]?.message && (
      <p
        id={`interview-${name}-error`}
        role="alert"
        className="text-destructive text-sm"
      >
        {errors[name]?.message}
      </p>
    )
  return (
    <form onSubmit={submit} noValidate className="space-y-4">
      <h3 className="font-semibold">
        {initial ? 'Edit interview' : 'Add interview'}
      </h3>
      <div className="grid gap-4 sm:grid-cols-2">
        {textFields.map((field) => (
          <div
            key={field.name}
            className={
              'multiline' in field ? 'space-y-2 sm:col-span-2' : 'space-y-2'
            }
          >
            <Label htmlFor={`interview-${field.name}`}>
              {field.label}
              {field.name === 'roundName' ? ' *' : ''}
            </Label>
            {'multiline' in field ? (
              <textarea
                {...fieldProps(field.name)}
                maxLength={field.max}
                className="border-input bg-background min-h-24 w-full rounded-md border px-3 py-2 text-sm"
              />
            ) : (
              <Input {...fieldProps(field.name)} maxLength={field.max} />
            )}
            {errorFor(field.name)}
          </div>
        ))}
        <div className="space-y-2">
          <Label htmlFor="interview-interviewType">Interview type *</Label>
          <select
            {...fieldProps('interviewType')}
            className="border-input bg-background h-10 w-full rounded-md border px-3 text-sm"
          >
            <option value="">Select type</option>
            {interviewTypes.map((value) => (
              <option key={value} value={value}>
                {value.replaceAll('_', ' ')}
              </option>
            ))}
          </select>
          {errorFor('interviewType')}
        </div>
        <div className="space-y-2">
          <Label htmlFor="interview-status">Interview status *</Label>
          <select
            {...fieldProps('status')}
            className="border-input bg-background h-10 w-full rounded-md border px-3 text-sm"
          >
            <option value="">Select status</option>
            {interviewStatuses.map((value) => (
              <option key={value} value={value}>
                {value}
              </option>
            ))}
          </select>
          {errorFor('status')}
        </div>
        <div className="space-y-2">
          <Label htmlFor="interview-scheduledAt">
            Scheduled date and time (local)
          </Label>
          <Input
            {...fieldProps('scheduledAt')}
            type="datetime-local"
            step="1"
          />
          <p className="text-muted-foreground text-xs">
            Ambiguous daylight-saving times follow your browser&apos;s time-zone
            rules.
          </p>
          {errorFor('scheduledAt')}
        </div>
      </div>
      <div className="flex flex-wrap gap-2">
        <Button type="submit" disabled={blocked || isSubmitting}>
          {isSubmitting ? 'Saving...' : 'Save interview'}
        </Button>
        <Button
          type="button"
          variant="outline"
          disabled={isSubmitting}
          onClick={cancel}
        >
          Cancel
        </Button>
      </div>
    </form>
  )
}
