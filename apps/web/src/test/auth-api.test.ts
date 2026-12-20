import {
  AxiosError,
  type AxiosAdapter,
  type InternalAxiosRequestConfig,
} from 'axios'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import * as auth from '@/features/auth/api/auth-api'
import type { SessionResponse } from '@/features/auth/api/auth-types'
import { apiClient } from '@/services/api/api-client'
import { ApiError } from '@/services/api/api-error'

const originalAdapter = apiClient.defaults.adapter
const message = {
  success: true,
  message: 'Accepted',
  data: null,
  timestamp: '2026-01-01T00:00:00Z',
}
const session: SessionResponse = {
  ...message,
  data: {
    accessToken: 'example-access',
    tokenType: 'Bearer',
    expiresIn: 900,
    expiresAt: '2026-01-01T00:15:00Z',
    sessionId: '00000000-0000-0000-0000-000000000001',
  },
}
const requestBody = (request: InternalAxiosRequestConfig) =>
  typeof request.data === 'string' ? JSON.parse(request.data) : request.data

describe('authentication API contracts', () => {
  let requests: InternalAxiosRequestConfig[]
  let responses: Record<string, unknown>

  beforeEach(() => {
    requests = []
    responses = {}
    document.cookie = 'XSRF-TOKEN=; Max-Age=0; Path=/'
    const adapter: AxiosAdapter = async (config) => {
      requests.push(config)
      return {
        data: responses[config.url ?? ''] ?? message,
        status:
          config.url === '/auth/logout' || config.url === '/auth/logout-all'
            ? 204
            : 200,
        statusText:
          config.url === '/auth/logout' || config.url === '/auth/logout-all'
            ? 'No Content'
            : 'OK',
        headers: {},
        config,
      }
    }
    apiClient.defaults.adapter = adapter
  })

  afterEach(() => {
    apiClient.defaults.adapter = originalAdapter
    document.cookie = 'XSRF-TOKEN=; Max-Age=0; Path=/'
  })

  it.each([
    [
      'register',
      '/auth/register',
      { email: 'dev@example.test', password: 'ExamplePassword@123' },
      () =>
        auth.register({
          email: 'dev@example.test',
          password: 'ExamplePassword@123',
        }),
    ],
    [
      'verifyEmail',
      '/auth/verify-email',
      { token: 'verification-token' },
      () => auth.verifyEmail({ token: 'verification-token' }),
    ],
    [
      'resendVerification',
      '/auth/resend-verification',
      { email: 'dev@example.test' },
      () => auth.resendVerification({ email: 'dev@example.test' }),
    ],
    [
      'forgotPassword',
      '/auth/forgot-password',
      { email: 'dev@example.test' },
      () => auth.forgotPassword({ email: 'dev@example.test' }),
    ],
    [
      'resetPassword',
      '/auth/reset-password',
      { token: 'reset-token', newPassword: 'ExamplePassword@123' },
      () =>
        auth.resetPassword({
          token: 'reset-token',
          newPassword: 'ExamplePassword@123',
        }),
    ],
  ] as const)(
    'sends %s with the documented method and payload',
    async (method, path, body, send) => {
      if (method === 'register')
        responses[path] = { ...message, data: { message: 'Accepted' } }
      const result = await send()
      expect(result).toEqual(responses[path] ?? message)
      expect(requests).toHaveLength(1)
      const request = requests[0]
      expect(request?.url).toBe(path)
      expect(request?.method).toBe('post')
      expect(request?.withCredentials).toBe(true)
      if (!request) throw new Error('Expected request')
      expect(requestBody(request)).toEqual(body)
    },
  )

  it('fetches the masked CSRF response without using it as a header token', async () => {
    responses['/auth/csrf'] = { ...message, data: 'masked-token' }
    expect(await auth.getCsrf()).toEqual(responses['/auth/csrf'])
    expect(requests[0]).toMatchObject({
      method: 'get',
      url: '/auth/csrf',
      withCredentials: true,
    })
  })

  it.each([
    ['login', '/auth/login'],
    ['refresh', '/auth/refresh'],
    ['logout', '/auth/logout'],
  ] as const)(
    'initializes CSRF and sends the plain cookie in %s',
    async (method, path) => {
      document.cookie = 'XSRF-TOKEN=plain%2Btoken; Path=/'
      responses['/auth/csrf'] = { ...message, data: 'different-masked-token' }
      responses[path] = method === 'logout' ? '' : session
      const result =
        method === 'login'
          ? await auth.login({
              email: 'dev@example.test',
              password: 'ExamplePassword@123',
            })
          : await auth[method]()
      expect(result).toEqual(method === 'logout' ? undefined : session)
      expect(requests.map((request) => [request.method, request.url])).toEqual([
        ['get', '/auth/csrf'],
        ['post', path],
      ])
      const request = requests[1]
      expect(request?.withCredentials).toBe(true)
      expect(request?.headers.get('X-XSRF-TOKEN')).toBe('plain+token')
      expect(request?.headers.get('Authorization')).toBeUndefined()
      if (!request) throw new Error('Expected request')
      expect(requestBody(request)).toEqual(
        method === 'login'
          ? { email: 'dev@example.test', password: 'ExamplePassword@123' }
          : undefined,
      )
    },
  )

  it('fails before a sensitive operation if the CSRF cookie is not available', async () => {
    await expect(auth.refresh()).rejects.toThrow('CSRF cookie is unavailable')
    expect(requests.map((request) => request.url)).toEqual(['/auth/csrf'])
  })

  it('fails safely for malformed CSRF cookie encoding', async () => {
    document.cookie = 'XSRF-TOKEN=%E0%A4%A; Path=/'
    await expect(auth.refresh()).rejects.toThrow('The CSRF cookie is invalid')
    expect(requests.map((request) => request.url)).toEqual(['/auth/csrf'])
  })

  it('does not send a sensitive request if CSRF initialization fails', async () => {
    apiClient.defaults.adapter = async (config) => {
      requests.push(config)
      throw new AxiosError('Network Error', 'ERR_NETWORK', config)
    }
    await expect(
      auth.login({
        email: 'dev@example.test',
        password: 'ExamplePassword@123',
      }),
    ).rejects.toBeInstanceOf(ApiError)
    expect(requests.map((request) => request.url)).toEqual(['/auth/csrf'])
  })

  it('sends a bearer token explicitly for logout-all without a body', async () => {
    const result = await auth.logoutAll('example-access')
    expect(result).toBeUndefined()
    expect(requests).toHaveLength(1)
    expect(requests[0]?.url).toBe('/auth/logout-all')
    expect(requests[0]?.method).toBe('post')
    expect(requests[0]?.withCredentials).toBe(true)
    expect(requests[0]?.headers.get('Authorization')).toBe(
      'Bearer example-access',
    )
    expect(requests[0]?.data).toBeUndefined()
  })

  it('normalizes server errors and does not retry CSRF rejection', async () => {
    document.cookie = 'XSRF-TOKEN=plain; Path=/'
    apiClient.defaults.adapter = async (config) => {
      requests.push(config)
      if (config.url === '/auth/csrf') {
        return {
          data: message,
          status: 200,
          statusText: 'OK',
          headers: {},
          config,
        }
      }
      throw new AxiosError('Forbidden', undefined, config, undefined, {
        config,
        data: {
          success: false,
          code: 'CSRF_REJECTED',
          message: 'Request rejected',
          errors: [],
          timestamp: message.timestamp,
        },
        status: 403,
        statusText: 'Forbidden',
        headers: {},
      })
    }
    const error = await auth
      .login({ email: 'dev@example.test', password: 'ExamplePassword@123' })
      .catch((failure: unknown) => failure)
    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({
      status: 403,
      message: 'Request rejected',
      details: { code: 'CSRF_REJECTED' },
    })
    expect(requests.map((request) => request.url)).toEqual([
      '/auth/csrf',
      '/auth/login',
    ])
  })
})
