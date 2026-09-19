import axios, { AxiosError, type AxiosInstance } from 'axios'
import type { ApiErrorBody, ApiErrorCode, ApiFieldError } from './types'

/**
 * A normalised error that every screen can handle the same way.
 *
 * Axios throws a sprawling AxiosError whose useful parts are buried. Screens
 * should never have to dig through `err.response.data` and guess at shapes, so
 * the response interceptor converts everything -- including network failures
 * and timeouts -- into this one class.
 */
export class ApiError extends Error {
  readonly status: number
  readonly code: ApiErrorCode
  readonly fieldErrors: ApiFieldError[]
  readonly correlationId?: string

  constructor(
    status: number,
    code: ApiErrorCode,
    message: string,
    fieldErrors: ApiFieldError[] = [],
    correlationId?: string,
  ) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
    this.correlationId = correlationId
  }

  /** Field errors keyed by field name, ready to feed into a form. */
  fieldErrorMap(): Record<string, string> {
    return Object.fromEntries(this.fieldErrors.map((fe) => [fe.field, fe.message]))
  }

  /** True when the request never reached the server. */
  get isNetworkError(): boolean {
    return this.status === 0
  }
}

/**
 * The shared Axios instance.
 *
 * Base URL is a relative "/api/v1" on purpose: in development the Vite dev
 * server proxies it to port 8080, and in production the reverse proxy serves
 * both from one origin. Same-origin requests avoid CORS entirely and let the
 * refresh token live in an httpOnly cookie later (Phase 3).
 */
export const apiClient: AxiosInstance = axios.create({
  baseURL: '/api/v1',
  timeout: 15_000,
  headers: { 'Content-Type': 'application/json' },
  withCredentials: true,
})

function isApiErrorBody(data: unknown): data is ApiErrorBody {
  return (
    typeof data === 'object' &&
    data !== null &&
    'error' in data &&
    'status' in data &&
    typeof (data as { status: unknown }).status === 'number'
  )
}

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    // The server answered with our standard error envelope.
    if (error.response && isApiErrorBody(error.response.data)) {
      const body = error.response.data
      return Promise.reject(
        new ApiError(body.status, body.error, body.message, body.fieldErrors ?? [], body.correlationId),
      )
    }

    // The server answered, but not in a shape we recognise (a proxy error page,
    // for example). Do not surface raw HTML to the user.
    if (error.response) {
      return Promise.reject(
        new ApiError(
          error.response.status,
          'INTERNAL_ERROR',
          'The server returned an unexpected response.',
        ),
      )
    }

    // No response at all: backend down, DNS failure, timeout, offline.
    const message =
      error.code === 'ECONNABORTED'
        ? 'The request timed out. Please try again.'
        : 'Could not reach the server. Check that the backend is running.'

    return Promise.reject(new ApiError(0, 'INTERNAL_ERROR', message))
  },
)

/*
 * PHASE 3 will add a request interceptor attaching the bearer token, and a
 * 401 handler that refreshes once and replays the original request while
 * queueing any concurrent calls. Deliberately not stubbed here -- an empty
 * interceptor that looks like auth is worse than no interceptor at all.
 */
