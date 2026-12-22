import { type AxiosAdapter } from 'axios'
import { afterEach, expect, it } from 'vitest'
import * as api from '@/features/resumes/api/resumes'
import { apiClient } from '@/services/api/api-client'
import { ApiError } from '@/services/api/api-error'

const original = apiClient.defaults.adapter
const resume = {
  id: 'one',
  title: 'Resume',
  activeVersionId: null,
  version: 2,
  createdAt: '2026-01-01',
  updatedAt: '2026-01-01',
  archivedAt: null,
}

afterEach(() => {
  apiClient.defaults.adapter = original
})

it('uses the existing resume endpoints and payloads', async () => {
  const calls: {
    method?: string
    url?: string
    data?: unknown
    params?: unknown
  }[] = []
  let data: unknown = resume
  apiClient.defaults.adapter = (async (config) => {
    calls.push({
      method: config.method,
      url: config.url,
      data: config.data ? JSON.parse(config.data) : undefined,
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
  data = { items: [resume], page: 0, size: 20, totalElements: 1, totalPages: 1 }
  await api.listResumes(0, true)
  data = { resume, versions: [] }
  await api.getResume('id/one')
  data = resume
  await api.createResume('Resume')
  await api.renameResume('id/one', 'New', 2)
  await api.archiveResume('id/one')
  await api.restoreResume('id/one')
  expect(calls.map((call) => `${call.method} ${call.url}`)).toEqual([
    'get /resumes',
    'get /resumes/id%2Fone',
    'post /resumes',
    'put /resumes/id%2Fone',
    'post /resumes/id%2Fone/archive',
    'post /resumes/id%2Fone/restore',
  ])
  expect(calls[0]?.params).toEqual({ page: 0, size: 20, archived: true })
  expect(calls[2]?.data).toEqual({ title: 'Resume' })
  expect(calls[3]?.data).toEqual({ title: 'New', expectedVersion: 2 })
})

it('rejects malformed API responses', async () => {
  apiClient.defaults.adapter = async (config) => ({
    data: { success: true, data: { ...resume, version: null } },
    status: 200,
    statusText: 'OK',
    headers: {},
    config,
  })
  await expect(api.createResume('Resume')).rejects.toBeInstanceOf(ApiError)
})
