import axios, {
  AxiosError,
  type AxiosInstance,
  type InternalAxiosRequestConfig,
} from 'axios'
import { tokenStore } from './tokenStore'
import type { ApiErrorBody, ApiErrorCode, ApiFieldError, LoginResponse } from './types'

/**
 * A normalised error that every screen can handle the same way.
 *
 * Axios throws a sprawling AxiosError whose useful parts are buried. Screens
 * should never dig through `err.response.data` and guess at shapes, so the
 * response interceptor converts everything -- including network failures and
 * timeouts -- into this one class.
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
 * both from one origin. Same-origin requests avoid CORS entirely and allow the
 * refresh token to move into an httpOnly cookie later.
 */
export const apiClient: AxiosInstance = axios.create({
  baseURL: '/api/v1',
  timeout: 15_000,
  headers: { 'Content-Type': 'application/json' },
  withCredentials: true,
})

/* -------------------------------------------------------------------------- */
/* Request: attach the bearer token                                           */
/* -------------------------------------------------------------------------- */

apiClient.interceptors.request.use((config) => {
  const token = tokenStore.getAccessToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

/* -------------------------------------------------------------------------- */
/* Response: refresh once on 401, then replay                                 */
/* -------------------------------------------------------------------------- */

/** Called when the session cannot be recovered. Set by the auth provider. */
let onSessionExpired: (() => void) | null = null

export function setSessionExpiredHandler(handler: () => void): void {
  onSessionExpired = handler
}

/** Endpoints where a 401 is the answer, not a signal to refresh. */
const NO_REFRESH_PATHS = ['/auth/login', '/auth/refresh', '/auth/logout', '/auth/phone/']

/**
 * The in-flight refresh, if any.
 *
 * This single promise is what stops a burst of concurrent 401s from firing a
 * refresh each. Because refresh tokens ROTATE server-side, parallel refreshes
 * would invalidate one another and the second would look like token theft --
 * logging the user out instead of recovering them.
 */
let refreshInFlight: Promise<string> | null = null

async function refreshAccessToken(): Promise<string> {
  const refreshToken = tokenStore.getRefreshToken()
  if (!refreshToken) {
    throw new ApiError(401, 'TOKEN_INVALID', 'Session expired')
  }

  // A bare axios call, not apiClient: using the instance would recurse back
  // through this same interceptor.
  const { data } = await axios.post<LoginResponse>('/api/v1/auth/refresh', { refreshToken }, {
    headers: { 'Content-Type': 'application/json' },
    withCredentials: true,
  })

  tokenStore.set(data.accessToken, data.refreshToken)
  return data.accessToken
}

interface RetriableRequest extends InternalAxiosRequestConfig {
  _retried?: boolean
}

apiClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const original = error.config as RetriableRequest | undefined
    const status = error.response?.status
    const url = original?.url ?? ''

    const canRefresh =
      status === 401 &&
      original != null &&
      !original._retried &&
      !NO_REFRESH_PATHS.some((path) => url.includes(path)) &&
      tokenStore.getRefreshToken() != null

    if (canRefresh) {
      original._retried = true
      try {
        refreshInFlight ??= refreshAccessToken().finally(() => {
          refreshInFlight = null
        })
        const newToken = await refreshInFlight

        original.headers.Authorization = `Bearer ${newToken}`
        return apiClient(original)
      } catch {
        // Refresh failed: the session is genuinely over.
        tokenStore.clear()
        onSessionExpired?.()
        return Promise.reject(
          new ApiError(401, 'TOKEN_EXPIRED', 'Your session has expired. Please sign in again.'),
        )
      }
    }

    // A download (a PDF, an export) that is refused still answers with the
    // standard error, but packed as a file: unpack it so its message shows.
    if (error.response?.data instanceof Blob && error.response.data.type.includes('json')) {
      try {
        error.response.data = JSON.parse(await error.response.data.text())
      } catch {
        // Not readable after all: falls through to the generic message.
      }
    }

    return Promise.reject(toApiError(error))
  },
)

function isApiErrorBody(data: unknown): data is ApiErrorBody {
  return (
    typeof data === 'object' &&
    data !== null &&
    'error' in data &&
    'status' in data &&
    typeof (data as { status: unknown }).status === 'number'
  )
}

function toApiError(error: AxiosError): ApiError {
  // The server answered with our standard error envelope.
  if (error.response && isApiErrorBody(error.response.data)) {
    const body = error.response.data
    return new ApiError(
      body.status,
      body.error,
      body.message,
      body.fieldErrors ?? [],
      body.correlationId,
    )
  }

  // The server answered, but not in a shape we recognise (a proxy error page,
  // for example). Never surface raw HTML to the user.
  if (error.response) {
    return new ApiError(
      error.response.status,
      'INTERNAL_ERROR',
      'The server returned an unexpected response.',
    )
  }

  // No response at all: backend down, DNS failure, timeout, offline.
  const message =
    error.code === 'ECONNABORTED'
      ? 'The request timed out. Please try again.'
      : 'Could not reach the server. Check that the backend is running.'

  return new ApiError(0, 'INTERNAL_ERROR', message)
}

/**
 * An image the API serves only to signed-in users (a logo, a photo).
 * Fetched through this client because an <img src> cannot carry the
 * in-memory access token.
 *
 * @param path an API path the server returned, e.g. "/students/…/photo?v=…"
 */
export async function fetchImage(path: string): Promise<Blob> {
  const { data } = await apiClient.get<Blob>(path, { responseType: 'blob' })
  return data
}

/**
 * The same image as a data: URL, ready for an <img>. Nothing to revoke, so
 * it can live in the query cache and be shown without an effect.
 */
export async function fetchImageDataUrl(path: string): Promise<string> {
  const blob = await fetchImage(path)
  // An empty answer (204: no picture) gives '', which shows as "no picture" (2026-11-13).
  if (!blob || blob.size === 0) return ''
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result))
    reader.onerror = () => reject(reader.error ?? new Error('Could not read the image'))
    reader.readAsDataURL(blob)
  })
}
