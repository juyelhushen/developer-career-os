import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { describe, expect, it } from 'vitest'
import { apiClient } from '@/services/api/api-client'
import { ApiError, normalizeApiError } from '@/services/api/api-error'

describe('API client', () => {
  it('uses the configured base URL, credentials, timeout and CSRF conventions', () => {
    expect(apiClient.defaults.baseURL).toBe('http://localhost:8080/api/v1')
    expect(apiClient.defaults.timeout).toBe(15_000)
    expect(apiClient.defaults.withCredentials).toBe(true)
    expect(apiClient.defaults.xsrfCookieName).toBe('XSRF-TOKEN')
    expect(apiClient.defaults.xsrfHeaderName).toBe('X-XSRF-TOKEN')
  })

  it('limits cross-origin CSRF header inclusion to the configured API origin', async () => {
    const xsrf = apiClient.defaults.withXSRFToken
    expect(typeof xsrf).toBe('function')
    if (typeof xsrf !== 'function')
      throw new Error('Expected CSRF origin check')

    const config = await axios
      .create()
      .get<InternalAxiosRequestConfig>('/auth/login', {
        baseURL: 'http://localhost:8080/api/v1',
        adapter: (request) =>
          Promise.resolve({
            data: request,
            status: 200,
            statusText: 'OK',
            headers: {},
            config: request,
          }),
      })
    const request = config.data
    expect(xsrf(request)).toBe(true)
    expect(xsrf({ ...request, url: 'https://other.example/path' })).toBe(false)
  })

  it('normalizes backend and network errors without retaining request credentials', () => {
    const response = {
      success: false,
      code: 'INVALID_CREDENTIALS',
      message: 'Invalid credentials',
      errors: [],
      timestamp: '2026-01-01T00:00:00Z',
    }
    const error = new AxiosError(
      'request failed',
      undefined,
      undefined,
      undefined,
      {
        data: response,
        status: 401,
        statusText: 'Unauthorized',
        headers: {},
        config: { headers: new axios.AxiosHeaders() },
      },
    )
    expect(normalizeApiError(error)).toMatchObject({
      name: 'ApiError',
      message: 'Invalid credentials',
      status: 401,
      details: response,
    })
    expect(normalizeApiError(new AxiosError('Network Error'))).toBeInstanceOf(
      ApiError,
    )
  })
})
