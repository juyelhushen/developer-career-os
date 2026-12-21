import { AxiosError, type AxiosAdapter } from 'axios'
import { QueryClient } from '@tanstack/react-query'
import { afterEach, describe, expect, it } from 'vitest'
import * as api from '@/features/applications/api/applications'
import {
  applicationKeys as keys,
  invalidateApplicationMutation,
  type ApplicationMutation,
} from '@/features/applications/api/query-keys'
import { apiClient } from '@/services/api/api-client'
import { ApiError } from '@/services/api/api-error'

const originalAdapter = apiClient.defaults.adapter
const application = {
  id: 'app',
  companyName: 'Acme',
  jobTitle: 'Engineer',
  description: null,
  jobUrl: null,
  location: null,
  workMode: 'REMOTE',
  employmentType: 'FULL_TIME',
  minimumSalary: 10,
  maximumSalary: 20,
  currency: 'INR',
  source: null,
  postedDate: null,
  applicationStatus: 'SAVED',
  appliedDate: null,
  notes: null,
  version: 3,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
  archivedAt: null,
}
const interview = {
  id: 'round',
  applicationId: 'app',
  roundName: 'Coding',
  interviewType: 'CODING',
  scheduledAt: '2027-01-01T00:00:00Z',
  status: 'SCHEDULED',
  interviewerName: null,
  notes: null,
  feedback: null,
  outcome: null,
  version: 2,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
}
const history = {
  previousStatus: null,
  newStatus: 'SAVED',
  changedAt: '2026',
  note: null,
}
const page = (items: unknown[]) => ({
  items,
  page: 0,
  size: 20,
  totalElements: items.length,
  totalPages: 1,
})

afterEach(() => {
  apiClient.defaults.adapter = originalAdapter
})

describe('application API', () => {
  it('uses the exact endpoints, verbs, parameters and request bodies', async () => {
    const calls: {
      method?: string
      url?: string
      body: unknown
      params: unknown
    }[] = []
    let data: unknown = application
    apiClient.defaults.adapter = (async (config) => {
      calls.push({
        method: config.method,
        url: config.url,
        body: config.data ? JSON.parse(config.data) : undefined,
        params: config.params,
      })
      return {
        data: { success: true, data },
        status: 200,
        statusText: 'OK',
        headers: {},
        config,
      }
    }) satisfies AxiosAdapter
    const create = {
      companyName: 'Acme',
      jobTitle: 'Engineer',
      minimumSalary: 10,
    }
    const update = { ...create, expectedVersion: 3 }
    const transition = {
      status: 'APPLIED' as const,
      expectedVersion: 4,
      note: 'note',
    }
    const round = {
      roundName: 'Coding',
      interviewType: 'CODING' as const,
      status: 'SCHEDULED' as const,
      scheduledAt: interview.scheduledAt,
    }
    expect(await api.createApplication(create)).toEqual(application)
    data = page([application])
    await api.listApplications({
      page: 1,
      size: 10,
      sort: 'companyName,asc',
      status: 'SAVED',
      company: 'A',
      title: 'E',
    })
    data = application
    await api.getApplication('app/id')
    await api.updateApplication('app/id', update)
    await api.archiveApplication('app/id')
    await api.restoreApplication('app/id')
    await api.changeApplicationStatus('app/id', transition)
    data = [history]
    expect(await api.getStatusHistory('app/id')).toEqual([history])
    data = interview
    await api.createInterview('app/id', round)
    data = [interview]
    await api.listInterviews('app/id')
    data = interview
    await api.updateInterview('app/id', 'round/id', {
      ...round,
      expectedVersion: 2,
    })
    await api.deleteInterview('app/id', 'round/id')
    data = page([{ interview, companyName: 'Acme', jobTitle: 'Engineer' }])
    expect(
      (await api.listUpcomingInterviews({ page: 2, size: 5 })).items[0]
        ?.interview,
    ).toEqual(interview)
    expect(calls.map(({ method, url }) => `${method} ${url}`)).toEqual([
      'post /applications',
      'get /applications',
      'get /applications/app%2Fid',
      'put /applications/app%2Fid',
      'post /applications/app%2Fid/archive',
      'post /applications/app%2Fid/restore',
      'post /applications/app%2Fid/status',
      'get /applications/app%2Fid/status-history',
      'post /applications/app%2Fid/interviews',
      'get /applications/app%2Fid/interviews',
      'put /applications/app%2Fid/interviews/round%2Fid',
      'delete /applications/app%2Fid/interviews/round%2Fid',
      'get /applications/upcoming-interviews',
    ])
    expect(calls[1]?.params).toEqual({
      page: 1,
      size: 10,
      sort: 'companyName,asc',
      status: 'SAVED',
      company: 'A',
      title: 'E',
    })
    expect(calls[3]?.body).toEqual(update)
    expect(calls[6]?.body).toEqual(transition)
    expect(calls[10]?.body).toEqual({ ...round, expectedVersion: 2 })
    expect(calls[12]?.params).toEqual({ page: 2, size: 5 })
  })

  it('retains future response fields and rejects malformed envelopes', async () => {
    let data: unknown = { ...application, futureField: 'retained' }
    apiClient.defaults.adapter = async (config) => ({
      data: { success: true, data },
      status: 200,
      statusText: 'OK',
      headers: {},
      config,
    })
    expect(await api.getApplication('app')).toMatchObject({
      futureField: 'retained',
    })
    data = { ...application, version: null }
    await expect(api.getApplication('app')).rejects.toBeInstanceOf(ApiError)
  })

  it.each([400, 404, 409])(
    'normalizes HTTP %i without replaying writes',
    async (status) => {
      let calls = 0
      apiClient.defaults.adapter = async (config) => {
        calls++
        throw new AxiosError('failed', undefined, config, undefined, {
          data: {
            success: false,
            code: 'TEST_ERROR',
            message: 'Rejected',
            errors: [],
            timestamp: '2026',
          },
          status,
          statusText: 'Error',
          headers: {},
          config,
        })
      }
      await expect(
        api.updateApplication('app', {
          companyName: 'A',
          jobTitle: 'B',
          expectedVersion: 1,
        }),
      ).rejects.toMatchObject({
        name: 'ApiError',
        status,
        message: 'Rejected',
        details: { code: 'TEST_ERROR' },
      })
      expect(calls).toBe(1)
    },
  )
})

describe('application query keys and invalidation', () => {
  it('isolates sessions and snapshots filter parameters', () => {
    const params = { page: 1 }
    const key = keys.list('one', params)
    params.page = 2
    expect(key).toEqual(keys.list('one', { page: 1 }))
    expect(key).not.toEqual(keys.list('two', { page: 1 }))
    expect(keys.detail('one', 'a')).not.toEqual(keys.detail('two', 'a'))
    expect(keys.history('one', 'a')).not.toEqual(keys.history('two', 'a'))
    expect(keys.interviews('one', 'a')).not.toEqual(keys.interviews('two', 'a'))
    expect(keys.upcoming('one')).not.toEqual(keys.upcoming('two'))
  })

  it.each([
    [{ kind: 'create' }, ['list', 'dashboard']],
    [{ kind: 'update', applicationId: 'a' }, ['list', 'detail', 'upcoming']],
    [
      { kind: 'archive', applicationId: 'a' },
      ['list', 'detail', 'upcoming', 'dashboard'],
    ],
    [
      { kind: 'restore', applicationId: 'a' },
      ['list', 'detail', 'upcoming', 'dashboard'],
    ],
    [
      { kind: 'status', applicationId: 'a' },
      ['list', 'detail', 'history', 'dashboard'],
    ],
    [{ kind: 'interview', applicationId: 'a' }, ['interviews', 'upcoming']],
  ] satisfies [ApplicationMutation, string[]][])(
    'invalidates affected queries for $kind only within its session',
    async (mutation, expected) => {
      const client = new QueryClient()
      const queries = (session: string) => ({
        list: keys.list(session, { page: 1 }),
        detail: keys.detail(session, 'a'),
        history: keys.history(session, 'a'),
        interviews: keys.interviews(session, 'a'),
        upcoming: keys.upcoming(session, { size: 10 }),
        dashboard: keys.dashboard(session),
      })
      const a = queries('a-session')
      const b = queries('b-session')
      for (const key of [...Object.values(a), ...Object.values(b)])
        client.setQueryData(key, 'cached')
      await invalidateApplicationMutation(client, 'a-session', mutation)
      for (const [name, key] of Object.entries(a))
        expect(client.getQueryState(key)?.isInvalidated, name).toBe(
          expected.includes(name),
        )
      for (const key of Object.values(b))
        expect(client.getQueryState(key)?.isInvalidated).toBe(false)
      client.clear()
    },
  )
})
