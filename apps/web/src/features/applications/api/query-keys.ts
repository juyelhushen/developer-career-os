import type { QueryClient } from '@tanstack/react-query'
import type { ApplicationListParams, PaginationParams } from './applications'

export const applicationKeys = {
  root: (sessionId: string) => ['applications', sessionId] as const,
  lists: (sessionId: string) =>
    [...applicationKeys.root(sessionId), 'list'] as const,
  list: (sessionId: string, params: ApplicationListParams = {}) =>
    [...applicationKeys.lists(sessionId), { ...params }] as const,
  detail: (sessionId: string, applicationId: string) =>
    [...applicationKeys.root(sessionId), 'detail', applicationId] as const,
  history: (sessionId: string, applicationId: string) =>
    [...applicationKeys.root(sessionId), 'history', applicationId] as const,
  interviews: (sessionId: string, applicationId: string) =>
    [...applicationKeys.root(sessionId), 'interviews', applicationId] as const,
  upcomingRoot: (sessionId: string) =>
    [...applicationKeys.root(sessionId), 'upcoming'] as const,
  upcoming: (sessionId: string, params: PaginationParams = {}) =>
    [...applicationKeys.upcomingRoot(sessionId), { ...params }] as const,
  dashboard: (sessionId: string) =>
    ['application-dashboard', sessionId] as const,
}

export type ApplicationMutation =
  | { kind: 'create' }
  | {
      kind: 'update' | 'archive' | 'restore' | 'status' | 'interview'
      applicationId: string
    }

export async function invalidateApplicationMutation(
  client: QueryClient,
  sessionId: string,
  mutation: ApplicationMutation,
): Promise<void> {
  const keys: readonly (readonly unknown[])[] =
    mutation.kind === 'create'
      ? [applicationKeys.lists(sessionId), applicationKeys.dashboard(sessionId)]
      : mutation.kind === 'interview'
        ? [
            applicationKeys.interviews(sessionId, mutation.applicationId),
            applicationKeys.upcomingRoot(sessionId),
          ]
        : [
            applicationKeys.lists(sessionId),
            applicationKeys.detail(sessionId, mutation.applicationId),
            ...(mutation.kind === 'status'
              ? [
                  applicationKeys.history(sessionId, mutation.applicationId),
                  applicationKeys.dashboard(sessionId),
                ]
              : []),
            ...(mutation.kind === 'archive' || mutation.kind === 'restore'
              ? [
                  applicationKeys.upcomingRoot(sessionId),
                  applicationKeys.dashboard(sessionId),
                ]
              : []),
            ...(mutation.kind === 'update'
              ? [applicationKeys.upcomingRoot(sessionId)]
              : []),
          ]
  await Promise.all(
    keys.map((queryKey) => client.invalidateQueries({ queryKey })),
  )
}
