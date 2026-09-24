import { ApiError } from '@/api/client'

export interface PortalErrorCopy {
  title: string
  message: string
  /** Worth offering "Try again": the failure may be temporary. */
  retryable: boolean
}

/**
 * What to tell a family when a portal request fails.
 *
 * The server decides every one of these; this only words them. A 404 on a
 * child is worded as "not available" rather than "does not exist" on
 * purpose: the server gives the same answer for another family's child, a
 * child whose access was switched off, and an id that was never real, and
 * the screen should not pretend to know which.
 */
export function describePortalError(error: unknown, subject = 'this page'): PortalErrorCopy {
  if (!(error instanceof ApiError)) {
    return { title: 'Something went wrong', message: 'An unexpected error occurred.', retryable: true }
  }
  if (error.isNetworkError) {
    return { title: 'Cannot reach the school', message: error.message, retryable: true }
  }
  if (error.status === 401) {
    return {
      title: 'Your session has ended',
      message: 'Please sign in again to continue.',
      retryable: false,
    }
  }
  if (error.status === 403 && error.code === 'PASSWORD_CHANGE_REQUIRED') {
    return {
      title: 'Choose a new password first',
      message: 'Your school set a temporary password. Replace it to continue.',
      retryable: false,
    }
  }
  if (error.status === 403) {
    return {
      title: 'Not available to your account',
      message:
        'Your account does not have access to this. If you think it should, please contact the school office.',
      retryable: false,
    }
  }
  if (error.status === 404) {
    return {
      title: 'Not available',
      message: `We could not find ${subject}, or it is not shared with your account.`,
      retryable: false,
    }
  }
  if (error.status >= 400 && error.status < 500) {
    return { title: 'Could not show this', message: error.message, retryable: false }
  }
  return { title: 'Something went wrong', message: error.message, retryable: true }
}
