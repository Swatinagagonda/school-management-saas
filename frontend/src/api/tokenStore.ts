/**
 * Where the session tokens live.
 *
 * <p><strong>The access token is held in memory only.</strong> Anything written
 * to localStorage is readable by any script that runs on the page, so an XSS
 * bug becomes a stolen session rather than a contained defect. Memory storage
 * means the token dies with the tab.
 *
 * <p>The refresh token is currently kept in localStorage so that a page reload
 * does not sign the user out. That is a deliberate, documented trade-off and
 * the weakest link in the current design: it is replaced by an httpOnly cookie
 * in Phase 16, once frontend and backend are served from one origin. An
 * httpOnly cookie cannot be read by JavaScript at all.
 */

const REFRESH_TOKEN_KEY = 'sm.refreshToken'

/** In memory, never persisted. */
let accessToken: string | null = null

export const tokenStore = {
  getAccessToken(): string | null {
    return accessToken
  },

  setAccessToken(token: string | null): void {
    accessToken = token
  },

  getRefreshToken(): string | null {
    try {
      return localStorage.getItem(REFRESH_TOKEN_KEY)
    } catch {
      // Private mode, blocked site data, or a sandboxed iframe. The app must
      // still work; the user simply has to sign in again after a reload.
      return null
    }
  },

  setRefreshToken(token: string | null): void {
    try {
      if (token) {
        localStorage.setItem(REFRESH_TOKEN_KEY, token)
      } else {
        localStorage.removeItem(REFRESH_TOKEN_KEY)
      }
    } catch {
      // Ignore: storage being unavailable must not break login.
    }
  },

  set(accessTokenValue: string, refreshTokenValue: string): void {
    this.setAccessToken(accessTokenValue)
    this.setRefreshToken(refreshTokenValue)
  },

  clear(): void {
    this.setAccessToken(null)
    this.setRefreshToken(null)
  },
}
