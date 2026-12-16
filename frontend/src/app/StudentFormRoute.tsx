import { lazy } from 'react'

/**
 * The student form, loaded on demand on its own (not through the router's page()) so its "admission" prop keeps its
 * type. In a file of its own so the router file holds no component (fast refresh).
 */
export const StudentFormPage = lazy(async () => ({ default: (await import('@/features/students/StudentFormPage')).StudentFormPage }))
