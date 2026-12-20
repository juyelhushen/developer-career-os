import { describe, expect, it } from 'vitest'
import { parseEnvironment } from '@/lib/env'

describe('public environment', () => {
  it('accepts a valid API URL', () => {
    expect(
      parseEnvironment({
        VITE_API_BASE_URL: 'https://api.example.test/api/v1',
      }),
    ).toEqual({
      apiBaseUrl: 'https://api.example.test/api/v1',
    })
  })

  it.each([
    undefined,
    '',
    'not a URL',
    '/api/v1',
    'ftp://example.test/api',
    'https://user:password@example.test/api',
    'https://example.test/api?token=secret',
  ])('rejects invalid API configuration without echoing the value', (value) => {
    expect(() => parseEnvironment({ VITE_API_BASE_URL: value })).toThrow(
      'Invalid frontend environment:',
    )
  })
})
