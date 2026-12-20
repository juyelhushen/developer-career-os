import { z } from 'zod'
import {
  employmentTypes,
  skillCategories,
  proficiencyLevels,
  experienceLevels,
  workModes,
} from '@/features/dashboard/api/career-profile'

export type Field = {
  name: string
  label: string
  kind?:
    'text' | 'textarea' | 'date' | 'number' | 'checkbox' | 'select' | 'list'
  required?: boolean
  max?: number
  options?: readonly string[]
  maxItems?: number
  hint?: string
}
export type Section = { id: string; title: string; fields: Field[] }
const dateFields: [Field, Field] = [
  { name: 'startDate', label: 'Start date', kind: 'date' },
  { name: 'endDate', label: 'End date', kind: 'date' },
]
export const personal: Section = {
  id: 'personal',
  title: 'Personal information',
  fields: [
    { name: 'fullName', label: 'Full name', required: true, max: 120 },
    {
      name: 'email',
      label: 'Contact email',
      required: true,
      max: 254,
      hint: 'This is profile contact information, not your login email.',
    },
    { name: 'phone', label: 'Phone', max: 20 },
    { name: 'location', label: 'Location', max: 120 },
    { name: 'linkedinUrl', label: 'LinkedIn URL', max: 2048 },
    { name: 'githubUrl', label: 'GitHub URL', max: 2048 },
    { name: 'portfolioUrl', label: 'Portfolio URL', max: 2048 },
  ],
}
export const summary: Section = {
  id: 'summary',
  title: 'Professional summary',
  fields: [
    { name: 'headline', label: 'Professional headline', max: 160 },
    { name: 'summary', label: 'Summary', kind: 'textarea', max: 3000 },
  ],
}
export const experience: Section = {
  id: 'experience',
  title: 'Work experience',
  fields: [
    { name: 'companyName', label: 'Company', required: true, max: 150 },
    { name: 'jobTitle', label: 'Job title', required: true, max: 150 },
    {
      name: 'employmentType',
      label: 'Employment type',
      kind: 'select',
      options: employmentTypes,
    },
    { name: 'location', label: 'Location', max: 120 },
    { ...dateFields[0], required: true },
    dateFields[1],
    { name: 'currentlyWorking', label: 'Currently working', kind: 'checkbox' },
    { name: 'description', label: 'Description', kind: 'textarea' },
  ],
}
export const skills: Section = {
  id: 'skills',
  title: 'Technical skills',
  fields: [
    { name: 'name', label: 'Name', required: true, max: 80 },
    {
      name: 'category',
      label: 'Category',
      kind: 'select',
      required: true,
      options: skillCategories,
    },
    {
      name: 'proficiency',
      label: 'Proficiency',
      kind: 'select',
      required: true,
      options: proficiencyLevels,
    },
    { name: 'yearsOfExperience', label: 'Years of experience', kind: 'number' },
  ],
}
export const education: Section = {
  id: 'education',
  title: 'Education',
  fields: [
    { name: 'institution', label: 'Institution', required: true, max: 200 },
    { name: 'degree', label: 'Degree', required: true, max: 120 },
    { name: 'fieldOfStudy', label: 'Field of study', max: 150 },
    { name: 'location', label: 'Location', max: 120 },
    ...dateFields,
    { name: 'grade', label: 'Grade', max: 30 },
    { name: 'gradeScale', label: 'Grade scale', max: 30 },
  ],
}
export const projects: Section = {
  id: 'projects',
  title: 'Projects',
  fields: [
    { name: 'name', label: 'Name', required: true, max: 150 },
    {
      name: 'description',
      label: 'Description',
      kind: 'textarea',
      required: true,
    },
    { name: 'role', label: 'Role', max: 120 },
    { name: 'repositoryUrl', label: 'Repository URL', max: 2048 },
    { name: 'projectUrl', label: 'Project URL', max: 2048 },
    ...dateFields,
    {
      name: 'technologies',
      label: 'Technologies',
      kind: 'list',
      max: 80,
      maxItems: 30,
    },
  ],
}
export const preferences: Section = {
  id: 'preferences',
  title: 'Career preferences',
  fields: [
    {
      name: 'experienceLevel',
      label: 'Experience level',
      kind: 'select',
      options: experienceLevels,
    },
    {
      name: 'workMode',
      label: 'Work mode',
      kind: 'select',
      options: workModes,
    },
    { name: 'minimumSalary', label: 'Minimum salary', kind: 'number' },
    { name: 'maximumSalary', label: 'Maximum salary', kind: 'number' },
    {
      name: 'currency',
      label: 'Currency',
      required: true,
      max: 3,
      hint: 'Three uppercase letters, for example INR.',
    },
    {
      name: 'noticePeriodDays',
      label: 'Notice period in days',
      kind: 'number',
    },
    {
      name: 'targetRoles',
      label: 'Target roles',
      kind: 'list',
      max: 120,
      maxItems: 20,
    },
    {
      name: 'preferredLocations',
      label: 'Preferred locations',
      kind: 'list',
      max: 120,
      maxItems: 20,
    },
  ],
}

function isUrl(value: string) {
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
}
function isDate(value: string) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false
  const parsed = new Date(`${value}T00:00:00Z`)
  return (
    !Number.isNaN(parsed.getTime()) &&
    parsed.toISOString().slice(0, 10) === value
  )
}
export function sectionSchema(section: Section) {
  const shape: Record<string, z.ZodType> = {}
  for (const field of section.fields) {
    if (field.kind === 'checkbox') {
      shape[field.name] = z.boolean()
      continue
    }
    if (field.kind === 'list') {
      shape[field.name] = z
        .array(
          z
            .string()
            .trim()
            .min(1)
            .max(field.max ?? 120),
        )
        .max(field.maxItems ?? 20)
        .refine(
          (values) =>
            new Set(values.map((value) => value.toLocaleLowerCase())).size ===
            values.length,
          'Duplicate values are not allowed.',
        )
      continue
    }
    let rule: z.ZodType<string> = z.string()
    if (field.required)
      rule = rule.refine((value) => !!value.trim(), 'This field is required.')
    if (field.max)
      rule = rule.refine(
        (value) => value.length <= field.max!,
        `Use at most ${field.max} characters.`,
      )
    shape[field.name] = rule.superRefine((value, ctx) => {
      if (!value) return
      if (field.kind === 'select' && !field.options?.includes(value))
        ctx.addIssue({ code: 'custom', message: 'Select a valid option.' })
      if (field.kind === 'date' && !isDate(value))
        ctx.addIssue({ code: 'custom', message: 'Enter a valid date.' })
      if (field.name.endsWith('Url') && !isUrl(value))
        ctx.addIssue({
          code: 'custom',
          message: 'Enter an absolute HTTP or HTTPS URL.',
        })
      if (field.name === 'email' && !z.email().safeParse(value).success)
        ctx.addIssue({
          code: 'custom',
          message: 'Enter a valid email address.',
        })
      if (field.name === 'currency' && !/^[A-Z]{3}$/.test(value))
        ctx.addIssue({
          code: 'custom',
          message: 'Use three uppercase letters.',
        })
      if (
        field.kind === 'number' &&
        (!Number.isFinite(Number(value)) ||
          Number(value) < 0 ||
          (field.name === 'yearsOfExperience' && Number(value) > 60) ||
          (field.name === 'noticePeriodDays' &&
            (!Number.isInteger(Number(value)) || Number(value) > 2147483647)))
      ) {
        ctx.addIssue({
          code: 'custom',
          message:
            field.name === 'yearsOfExperience'
              ? 'Enter a number between 0 and 60.'
              : 'Enter a valid nonnegative number.',
        })
      }
    })
  }
  return z.object(shape).superRefine((data, ctx) => {
    const start = data.startDate
    const end = data.endDate
    if (
      typeof start === 'string' &&
      typeof end === 'string' &&
      start &&
      end &&
      end < start
    )
      ctx.addIssue({
        code: 'custom',
        path: ['endDate'],
        message: 'End date cannot precede start date.',
      })
    if (section.id === 'experience' && typeof start === 'string' && start) {
      const now = new Date()
      const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
      if (start > today)
        ctx.addIssue({
          code: 'custom',
          path: ['startDate'],
          message: 'Start date cannot be in the future.',
        })
      if (data.currentlyWorking && end)
        ctx.addIssue({
          code: 'custom',
          path: ['endDate'],
          message: 'Current employment cannot have an end date.',
        })
    }
    if (
      data.minimumSalary &&
      data.maximumSalary &&
      Number(data.maximumSalary) < Number(data.minimumSalary)
    )
      ctx.addIssue({
        code: 'custom',
        path: ['maximumSalary'],
        message: 'Maximum salary must be at least the minimum.',
      })
  })
}
