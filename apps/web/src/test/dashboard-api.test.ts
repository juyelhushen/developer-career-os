import {
  AxiosError,
  type AxiosAdapter,
  type InternalAxiosRequestConfig,
} from 'axios'
import { afterEach, describe, expect, it } from 'vitest'
import { getCareerProfile } from '@/features/dashboard/api/career-profile'
import { apiClient, setAuthBridge } from '@/services/api/api-client'
import { ApiError } from '@/services/api/api-error'

const originalAdapter = apiClient.defaults.adapter
const data = {
  id: 'profile',
  createdAt: '2026',
  updatedAt: '2026',
  fullName: 'Ada Example',
  email: 'ada@example.test',
  phone: null,
  location: null,
  linkedinUrl: null,
  githubUrl: null,
  portfolioUrl: null,
  headline: null,
  summary: null,
  workExperiences: [],
  skills: [],
  educations: [],
  projects: [],
  careerPreferences: null,
}

function failure(
  config: InternalAxiosRequestConfig,
  status: number,
  code: string,
) {
  return new AxiosError('request failed', undefined, config, undefined, {
    status,
    statusText: 'Error',
    config,
    headers: {},
    data: {
      success: false,
      code,
      message: 'private message',
      errors: [],
      timestamp: '2026-01-01',
    },
  })
}

afterEach(() => {
  apiClient.defaults.adapter = originalAdapter
  setAuthBridge(null)
})

describe('career profile API', () => {
  it('uses the authenticated shared client and reads the real response envelope', async () => {
    setAuthBridge({
      getToken: () => 'example-access',
      getSessionId: () => 'session',
      refresh: async () => 'new',
    })
    let request: InternalAxiosRequestConfig | undefined
    apiClient.defaults.adapter = (async (config) => {
      request = config
      return {
        data: { success: true, data, message: 'ok', timestamp: '2026-01-01' },
        status: 200,
        statusText: 'OK',
        headers: {},
        config,
      }
    }) satisfies AxiosAdapter
    expect(await getCareerProfile()).toEqual(data)
    expect(request?.url).toBe('/career-profile')
    expect(request?.headers.get('Authorization')).toBe('Bearer example-access')
    expect(request?.withCredentials).toBe(true)
  })

  it('returns no profile only for the documented not-found error', async () => {
    apiClient.defaults.adapter = async (config) => {
      throw failure(config, 404, 'RESOURCE_NOT_FOUND')
    }
    expect(await getCareerProfile()).toBeNull()
    apiClient.defaults.adapter = async (config) => {
      throw failure(config, 404, 'OTHER_ERROR')
    }
    await expect(getCareerProfile()).rejects.toMatchObject({ status: 404 })
  })

  it('uses the existing refresh interceptor after an expired access token', async () => {
    let token = 'expired'
    let refreshes = 0
    const sent: string[] = []
    setAuthBridge({
      getToken: () => token,
      getSessionId: () => 'session',
      refresh: async () => {
        refreshes++
        token = 'renewed'
        return token
      },
    })
    apiClient.defaults.adapter = async (config) => {
      sent.push(String(config.headers.get('Authorization')))
      if (sent.length === 1) throw failure(config, 401, 'EXPIRED')
      return {
        data: { success: true, data },
        status: 200,
        statusText: 'OK',
        headers: {},
        config,
      }
    }
    expect(await getCareerProfile()).toEqual(data)
    expect(refreshes).toBe(1)
    expect(sent).toEqual(['Bearer expired', 'Bearer renewed'])
  })

  it('propagates normalized failures and rejects malformed success responses', async () => {
    apiClient.defaults.adapter = async (config) => {
      throw failure(config, 503, 'UNAVAILABLE')
    }
    await expect(getCareerProfile()).rejects.toBeInstanceOf(ApiError)
    apiClient.defaults.adapter = async (config) => ({
      data: { success: true, data: null },
      status: 200,
      statusText: 'OK',
      headers: {},
      config,
    })
    await expect(getCareerProfile()).rejects.toThrow(
      'Invalid career profile response.',
    )
  })
})
