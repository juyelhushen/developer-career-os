import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { toast } from 'sonner'
import { PageHeader } from '@/components/shared/PageHeader'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { useAuth } from '@/features/auth/hooks/useAuth'
import * as api from '@/features/dashboard/api/career-profile'
import { ApiError } from '@/services/api/api-error'
import { ProfileForm } from './ProfileForm'
import {
  personal,
  summary,
  experience,
  skills,
  education,
  projects,
  preferences,
  type Section,
} from './sections'

type Resource = Record<string, unknown> & { id: string }
type ListSection = {
  section: Section
  entries: Resource[]
  create: (payload: Record<string, unknown>) => Promise<unknown>
  update: (id: string, payload: Record<string, unknown>) => Promise<unknown>
  remove: (id: string) => Promise<void>
  title: (entry: Resource) => string
}

function Display({
  section,
  data,
}: {
  section: Section
  data: Record<string, unknown>
}) {
  return (
    <dl className="grid gap-3 text-sm sm:grid-cols-2">
      {section.fields.map((field) => {
        const value = data[field.name]
        return (
          <div key={field.name}>
            <dt className="text-muted-foreground text-xs">{field.label}</dt>
            <dd className="mt-1 break-words">
              {Array.isArray(value)
                ? value.join(', ') || 'Not provided'
                : typeof value === 'boolean'
                  ? value
                    ? 'Yes'
                    : 'No'
                  : value === null || value === undefined || value === ''
                    ? 'Not provided'
                    : String(value)}
            </dd>
          </div>
        )
      })}
    </dl>
  )
}

function SingleSection({
  section,
  data,
  write,
  empty,
}: {
  section: Section
  data: Record<string, unknown>
  write: (payload: Record<string, unknown>) => Promise<void>
  empty?: boolean
}) {
  const [editing, setEditing] = useState(false)
  return (
    <section id={section.id}>
      <Card>
        <CardHeader>
          <CardTitle>{section.title}</CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          {editing ? (
            <ProfileForm
              section={section}
              initial={data}
              save={async (payload) => {
                await write(payload)
                setEditing(false)
              }}
              cancel={() => setEditing(false)}
            />
          ) : (
            <>
              {empty ? (
                <p className="text-muted-foreground text-sm">
                  No career preferences added yet.
                </p>
              ) : (
                <Display section={section} data={data} />
              )}
              <Button variant="outline" onClick={() => setEditing(true)}>
                Edit {section.title}
              </Button>
            </>
          )}
        </CardContent>
      </Card>
    </section>
  )
}

function CollectionSection({
  config,
  perform,
}: {
  config: ListSection
  perform: (operation: () => Promise<unknown>) => Promise<void>
}) {
  const [editing, setEditing] = useState<string | null>(null)
  const [deleting, setDeleting] = useState<string | null>(null)
  const [deleteError, setDeleteError] = useState('')
  const edit = config.entries.find((entry) => entry.id === editing)
  return (
    <section id={config.section.id}>
      <Card>
        <CardHeader>
          <CardTitle>{config.section.title}</CardTitle>
        </CardHeader>
        <CardContent className="space-y-5">
          {config.entries.length === 0 && !editing && (
            <p className="text-muted-foreground text-sm">
              No {config.section.title.toLowerCase()} added yet.
            </p>
          )}
          {config.entries.map((entry) => (
            <div key={entry.id} className="space-y-3 rounded-lg border p-4">
              <h3 className="font-medium">{config.title(entry)}</h3>
              {editing === entry.id ? (
                <ProfileForm
                  section={config.section}
                  initial={edit ?? null}
                  save={async (payload) => {
                    await perform(() => config.update(entry.id, payload))
                    setEditing(null)
                  }}
                  cancel={() => setEditing(null)}
                />
              ) : (
                <>
                  <Display section={config.section} data={entry} />
                  <div className="flex flex-wrap gap-2">
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={!!editing || !!deleting}
                      onClick={() => setEditing(entry.id)}
                    >
                      Edit {config.title(entry)}
                    </Button>
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={!!editing || !!deleting}
                      onClick={() => {
                        setDeleting(entry.id)
                        setDeleteError('')
                      }}
                    >
                      Delete {config.title(entry)}
                    </Button>
                  </div>
                </>
              )}
              {deleting === entry.id && (
                <div role="alert" className="space-y-2">
                  <p className="text-sm">
                    Delete {config.title(entry)}? This cannot be undone.
                  </p>
                  {deleteError && (
                    <p className="text-destructive text-sm">{deleteError}</p>
                  )}
                  <div className="flex gap-2">
                    <Button
                      size="sm"
                      onClick={async (event) => {
                        const button = event.currentTarget
                        button.disabled = true
                        try {
                          await perform(() => config.remove(entry.id))
                          setDeleting(null)
                        } catch {
                          setDeleteError(
                            'Deletion could not be confirmed. Review the latest profile before trying again.',
                          )
                          button.disabled = false
                        }
                      }}
                    >
                      Confirm delete
                    </Button>
                    <Button
                      size="sm"
                      variant="outline"
                      onClick={() => setDeleting(null)}
                    >
                      Cancel
                    </Button>
                  </div>
                </div>
              )}
            </div>
          ))}
          {editing === 'new' ? (
            <ProfileForm
              section={config.section}
              initial={null}
              save={async (payload) => {
                await perform(() => config.create(payload))
                setEditing(null)
              }}
              cancel={() => setEditing(null)}
            />
          ) : (
            <Button
              variant="outline"
              disabled={!!editing || !!deleting}
              onClick={() => setEditing('new')}
            >
              Add {config.section.title.toLowerCase()}
            </Button>
          )}
        </CardContent>
      </Card>
    </section>
  )
}

function ProfileWorkspace({ sessionId }: { sessionId: string }) {
  const client = useQueryClient()
  const active = useRef(true)
  const query = useQuery({
    queryKey: api.careerProfileKey(sessionId),
    queryFn: ({ signal }) => api.getCareerProfile(signal),
    gcTime: 0,
  })
  useEffect(() => {
    active.current = true
    return () => {
      active.current = false
    }
  }, [])

  async function perform(operation: () => Promise<unknown>) {
    try {
      await operation()
      if (!active.current) return
      await client.invalidateQueries({
        queryKey: api.careerProfileKey(sessionId),
        exact: true,
      })
      if (active.current) toast.success('Profile saved.')
    } catch (error) {
      if (
        active.current &&
        (!(error instanceof ApiError) ||
          error.status === undefined ||
          error.status >= 500)
      ) {
        await client.invalidateQueries({
          queryKey: api.careerProfileKey(sessionId),
          exact: true,
        })
      }
      throw error
    }
  }
  if (query.isPending)
    return <p role="status">Loading your career profile...</p>
  if (query.isError)
    return (
      <div role="alert" className="space-y-3">
        <p>Your profile could not be loaded.</p>
        <Button onClick={() => void query.refetch()}>Try again</Button>
      </div>
    )
  const profile = query.data
  if (!profile)
    return (
      <div className="space-y-6">
        <p>Start with your name and contact details.</p>
        <Card>
          <CardHeader>
            <CardTitle>Personal information</CardTitle>
          </CardHeader>
          <CardContent>
            <ProfileForm
              section={personal}
              initial={null}
              save={(payload) =>
                perform(() =>
                  api.createProfile(api.profileRequestSchema.parse(payload)),
                )
              }
            />
          </CardContent>
        </Card>
      </div>
    )
  const collections: ListSection[] = [
    {
      section: experience,
      entries: profile.workExperiences,
      create: (p) => api.createExperience(api.experienceRequestSchema.parse(p)),
      update: (id, p) =>
        api.updateExperience(id, api.experienceRequestSchema.parse(p)),
      remove: api.deleteExperience,
      title: (e) => `${e.jobTitle} at ${e.companyName}`,
    },
    {
      section: skills,
      entries: profile.skills,
      create: (p) => api.createSkill(api.skillRequestSchema.parse(p)),
      update: (id, p) => api.updateSkill(id, api.skillRequestSchema.parse(p)),
      remove: api.deleteSkill,
      title: (e) => String(e.name),
    },
    {
      section: education,
      entries: profile.educations,
      create: (p) => api.createEducation(api.educationRequestSchema.parse(p)),
      update: (id, p) =>
        api.updateEducation(id, api.educationRequestSchema.parse(p)),
      remove: api.deleteEducation,
      title: (e) => `${e.degree} · ${e.institution}`,
    },
    {
      section: projects,
      entries: profile.projects,
      create: (p) => api.createProject(api.projectRequestSchema.parse(p)),
      update: (id, p) =>
        api.updateProject(id, api.projectRequestSchema.parse(p)),
      remove: api.deleteProject,
      title: (e) => String(e.name),
    },
  ]
  const navigation = [
    personal,
    summary,
    experience,
    skills,
    education,
    projects,
    preferences,
  ]
  return (
    <div className="space-y-6">
      <nav aria-label="Profile sections" className="flex flex-wrap gap-2">
        {navigation.map((item) => (
          <a
            key={item.id}
            href={`#${item.id}`}
            className="border-border hover:bg-accent rounded-full border px-3 py-1 text-sm"
          >
            {item.title}
          </a>
        ))}
      </nav>
      <SingleSection
        section={personal}
        data={profile}
        write={(payload) =>
          perform(() =>
            api.updateProfile(
              api.profileRequestSchema.parse({
                ...profile,
                ...Object.fromEntries(
                  personal.fields.map(({ name }) => [name, payload[name]]),
                ),
              }),
            ),
          )
        }
      />
      <SingleSection
        section={summary}
        data={profile}
        write={(payload) =>
          perform(() =>
            api.updateProfile(
              api.profileRequestSchema.parse({
                ...profile,
                ...Object.fromEntries(
                  summary.fields.map(({ name }) => [name, payload[name]]),
                ),
              }),
            ),
          )
        }
      />
      {collections.map((config) => (
        <CollectionSection
          key={config.section.id}
          config={config}
          perform={perform}
        />
      ))}
      <SingleSection
        section={preferences}
        empty={!profile.careerPreferences}
        data={
          profile.careerPreferences ?? {
            experienceLevel: null,
            workMode: null,
            minimumSalary: null,
            maximumSalary: null,
            currency: 'INR',
            noticePeriodDays: null,
            targetRoles: [],
            preferredLocations: [],
          }
        }
        write={(payload) =>
          perform(() =>
            api.updatePreferences(api.preferenceRequestSchema.parse(payload)),
          )
        }
      />
    </div>
  )
}

export function CareerProfilePage() {
  const { sessionId, isAuthenticated } = useAuth()
  return isAuthenticated && sessionId ? (
      <div className="space-y-6">
        <PageHeader
            title="Career Profile"
            description="Manage your experience, skills and career goals."
        />
        <ProfileWorkspace key={sessionId} sessionId={sessionId} />
      </div>
  ) : null
}
