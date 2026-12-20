import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { ApiError } from '@/services/api/api-error'
import { useSingleSubmit } from '@/features/auth/hooks/useSingleSubmit'
import { sectionSchema, type Section } from './sections'

type Values = Record<string, string | boolean | string[]>
type Props = {
  section: Section
  initial: Record<string, unknown> | null
  save: (payload: Record<string, unknown>) => Promise<void>
  cancel?: () => void
}

export function ProfileForm({ section, initial, save, cancel }: Props) {
  const defaults: Values = {}
  for (const field of section.fields) {
    const value = initial?.[field.name]
    defaults[field.name] =
      field.kind === 'checkbox'
        ? value === true
        : field.kind === 'list'
          ? Array.isArray(value)
            ? value.filter((v): v is string => typeof v === 'string')
            : []
          : value === null || value === undefined
            ? field.name === 'currency'
              ? 'INR'
              : ''
            : String(value)
  }
  const {
    register,
    handleSubmit,
    setValue,
    setError,
    clearErrors,
    control,
    formState: { errors, isSubmitting, dirtyFields },
  } = useForm<Values>({ defaultValues: defaults })
  const values = useWatch({ control })
  const [message, setMessage] = useState('')
  const [drafts, setDrafts] = useState<Record<string, string>>({})

  async function submitValues(form: Values) {
    setMessage('')
    clearErrors()
    if (
      section.fields.some(
        (field) => field.kind === 'list' && drafts[field.name]?.trim(),
      )
    ) {
      setMessage('Add or clear the pending list value before saving.')
      return
    }
    try {
      const parsed = sectionSchema(section).safeParse(form)
      if (!parsed.success) {
        for (const issue of parsed.error.issues) {
          const field = issue.path[0]
          if (typeof field === 'string')
            setError(field, { message: issue.message })
          else setMessage(issue.message)
        }
        return
      }
      const payload: Record<string, unknown> = { ...initial }
      for (const field of section.fields) {
        if (initial && !dirtyFields[field.name]) continue
        const value = form[field.name]
        payload[field.name] =
          field.kind === 'number'
            ? value === ''
              ? null
              : Number(value)
            : typeof value === 'string' && !value.trim()
              ? null
              : value
      }
      await save(payload)
    } catch (error) {
      let mapped = false
      if (error instanceof ApiError && error.details?.errors.length) {
        for (const issue of error.details.errors) {
          if (
            issue.field &&
            section.fields.some((f) => f.name === issue.field)
          ) {
            setError(issue.field, { message: issue.message })
            mapped = true
          }
        }
      }
      setMessage(
        error instanceof ApiError && error.status === 400
          ? mapped
            ? 'Please review the highlighted fields.'
            : error.details?.code === 'DUPLICATE_PROFILE_SKILL'
              ? 'This skill already exists on your profile.'
              : error.details?.code === 'PROFILE_ALREADY_EXISTS'
                ? 'A profile already exists. Reload to review it.'
                : 'The server rejected these values. Check dates, ranges, and required fields.'
          : 'Save could not be confirmed. Refresh and review the latest profile before trying again.',
      )
    }
  }
  const submit = useSingleSubmit(handleSubmit(submitValues))

  return (
    <form onSubmit={submit} noValidate className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2">
        {section.fields.map((field) => {
          const id = `${section.id}-${field.name}`
          const error = errors[field.name]?.message
          const errorText = typeof error === 'string' ? error : undefined
          const list = Array.isArray(values[field.name])
            ? (values[field.name] as string[])
            : []
          return (
            <div
              key={field.name}
              className={
                field.kind === 'textarea' || field.kind === 'list'
                  ? 'space-y-2 sm:col-span-2'
                  : 'space-y-2'
              }
            >
              {field.kind === 'checkbox' ? (
                <label
                  htmlFor={id}
                  className="flex items-center gap-2 text-sm font-medium"
                >
                  <input
                    id={id}
                    type="checkbox"
                    {...register(field.name, {
                      onChange: (event) => {
                        if (
                          field.name === 'currentlyWorking' &&
                          event.target.checked
                        )
                          setValue('endDate', '', { shouldDirty: true })
                      },
                    })}
                  />
                  {field.label}
                </label>
              ) : (
                <>
                  <Label htmlFor={id}>
                    {field.label}
                    {field.required ? ' *' : ''}
                  </Label>
                  {field.kind === 'select' ? (
                    <select
                      id={id}
                      {...register(field.name)}
                      className="border-input bg-background h-10 w-full rounded-md border px-3 text-sm"
                      aria-invalid={!!errorText}
                      aria-describedby={errorText ? `${id}-error` : undefined}
                    >
                      <option value="">Select an option</option>
                      {field.options?.map((option) => (
                        <option key={option} value={option}>
                          {option.replaceAll('_', ' ')}
                        </option>
                      ))}
                    </select>
                  ) : field.kind === 'textarea' ? (
                    <textarea
                      id={id}
                      {...register(field.name)}
                      className="border-input bg-background min-h-24 w-full rounded-md border px-3 py-2 text-sm"
                      aria-invalid={!!errorText}
                      aria-describedby={errorText ? `${id}-error` : undefined}
                    />
                  ) : field.kind === 'list' ? (
                    <>
                      <div className="flex gap-2">
                        <Input
                          id={id}
                          value={drafts[field.name] ?? ''}
                          onChange={(e) =>
                            setDrafts({
                              ...drafts,
                              [field.name]: e.target.value,
                            })
                          }
                          maxLength={field.max}
                        />
                        <Button
                          type="button"
                          variant="outline"
                          onClick={() => {
                            const entry = (drafts[field.name] ?? '').trim()
                            if (!entry) {
                              setError(field.name, {
                                message: 'Enter a value before adding.',
                              })
                              return
                            }
                            setValue(field.name, [...list, entry], {
                              shouldDirty: true,
                            })
                            setDrafts({ ...drafts, [field.name]: '' })
                          }}
                        >
                          Add
                        </Button>
                      </div>
                      <ul className="space-y-1">
                        {list.map((item, index) => (
                          <li
                            key={`${item}-${index}`}
                            className="flex items-center gap-3 text-sm"
                          >
                            {item}
                            <button
                              type="button"
                              className="text-primary underline"
                              onClick={() =>
                                setValue(
                                  field.name,
                                  list.filter((_, i) => i !== index),
                                  { shouldDirty: true },
                                )
                              }
                              aria-label={`Remove ${item} from ${field.label}`}
                            >
                              Remove
                            </button>
                          </li>
                        ))}
                      </ul>
                    </>
                  ) : (
                    <Input
                      id={id}
                      type={
                        field.kind === 'date'
                          ? 'date'
                          : field.kind === 'number'
                            ? 'number'
                            : field.name === 'email'
                              ? 'email'
                              : 'text'
                      }
                      step={
                        field.kind === 'number'
                          ? field.name === 'noticePeriodDays'
                            ? '1'
                            : 'any'
                          : undefined
                      }
                      disabled={
                        field.name === 'endDate' &&
                        section.id === 'experience' &&
                        values.currentlyWorking === true
                      }
                      {...register(field.name)}
                      aria-invalid={!!errorText}
                      aria-describedby={errorText ? `${id}-error` : undefined}
                    />
                  )}
                  {field.hint && (
                    <p className="text-muted-foreground text-xs">
                      {field.hint}
                    </p>
                  )}
                </>
              )}
              {errorText && (
                <p
                  id={`${id}-error`}
                  role="alert"
                  className="text-destructive text-xs"
                >
                  {errorText}
                </p>
              )}
            </div>
          )
        })}
      </div>
      {message && (
        <p role="alert" className="text-destructive text-sm">
          {message}
        </p>
      )}
      <div className="flex gap-2">
        <Button type="submit" disabled={isSubmitting}>
          {isSubmitting ? 'Saving...' : 'Save'}
        </Button>
        {cancel && (
          <Button
            type="button"
            variant="outline"
            disabled={isSubmitting}
            onClick={cancel}
          >
            Cancel
          </Button>
        )}
      </div>
    </form>
  )
}
