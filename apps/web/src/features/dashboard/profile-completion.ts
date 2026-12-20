import type { CareerProfile } from './api/career-profile'

const hasText = (value: string | null) => Boolean(value?.trim())

export function profileCompletion(profile: CareerProfile) {
  const preferences = profile.careerPreferences
  const sections = [
    {
      label: 'Basic details',
      description: 'Name and email',
      complete: hasText(profile.fullName) && hasText(profile.email),
    },
    {
      label: 'Professional overview',
      description: 'Headline and summary',
      complete: hasText(profile.headline) && hasText(profile.summary),
    },
    {
      label: 'Skills',
      description: 'At least one skill',
      complete: profile.skills.length > 0,
    },
    {
      label: 'Work experience',
      description: 'At least one experience',
      complete: profile.workExperiences.length > 0,
    },
    {
      label: 'Education',
      description: 'At least one education entry',
      complete: profile.educations.length > 0,
    },
    {
      label: 'Projects',
      description: 'At least one project',
      complete: profile.projects.length > 0,
    },
    {
      label: 'Career preferences',
      description: 'At least one preference',
      complete:
        preferences !== null &&
        (hasText(preferences.experienceLevel) ||
          hasText(preferences.workMode) ||
          preferences.minimumSalary !== null ||
          preferences.maximumSalary !== null ||
          hasText(preferences.currency) ||
          preferences.noticePeriodDays !== null ||
          preferences.targetRoles.some(hasText) ||
          preferences.preferredLocations.some(hasText)),
    },
  ]
  const completed = sections.filter((section) => section.complete).length
  return {
    sections,
    completed,
    percentage: Math.round((completed / sections.length) * 100),
  }
}
