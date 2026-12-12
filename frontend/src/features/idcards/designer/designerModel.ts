import type { CardLayer, CardLayerType, CardLayout, IdCardKind } from '@/api/endpoints/idCardDesign'

/**
 * The free card designer's model (owner, 2026-12-11, like sdev's ID card maker): what can be added, sensible starting
 * sizes in millimetres, and the small sums for snapping. The server draws the card from the same layout, so what is
 * placed here is what prints.
 */

/** Screen pixels per millimetre of card: an upright card shows about 324 x 514 pixels. */
export const SCALE = 6

/** How close, in millimetres, an edge or centre must come to snap to the card's edge or middle. */
export const SNAP_MM = 1

export const FIELD_LABELS: Record<string, string> = {
  NAME: 'Name', CLASS_SECTION: 'Class and section', ROLL_NUMBER: 'Roll number', BLOOD_GROUP: 'Blood group',
  VALID_TILL: 'Valid till', DATE_OF_BIRTH: 'Date of birth', ADMISSION_NUMBER: 'Admission number', GENDER: 'Gender',
  STUDENT_PHONE: "Student's phone", FATHER_NAME: "Father's name", MOTHER_NAME: "Mother's name",
  PARENT_PHONE: "Parent's phone", EMERGENCY_CONTACT: 'Emergency contact', HOME_ADDRESS: 'Home address',
  ACADEMIC_YEAR: 'Academic year', SCHOOL_NAME: 'School name', SCHOOL_ADDRESS: 'School address',
  SCHOOL_PHONE: 'School phone', SESSION: 'Session', DESIGNATION: 'Designation', EMPLOYEE_ID: 'Employee ID',
  DEPARTMENT: 'Department', JOINING_DATE: 'Joining date', STAFF_PHONE: 'Phone', EMAIL: 'Email',
  QUALIFICATION: 'Qualification', STAFF_TYPE: 'Staff type',
}

/** The details each kind of card can show (the server refuses the others). */
export const FIELDS: Record<IdCardKind, string[]> = {
  STUDENT: ['NAME', 'CLASS_SECTION', 'ROLL_NUMBER', 'BLOOD_GROUP', 'VALID_TILL', 'DATE_OF_BIRTH', 'ADMISSION_NUMBER',
    'GENDER', 'FATHER_NAME', 'MOTHER_NAME', 'PARENT_PHONE', 'STUDENT_PHONE', 'EMERGENCY_CONTACT', 'HOME_ADDRESS',
    'ACADEMIC_YEAR', 'SCHOOL_NAME', 'SCHOOL_ADDRESS', 'SCHOOL_PHONE', 'SESSION'],
  STAFF: ['NAME', 'DESIGNATION', 'EMPLOYEE_ID', 'DEPARTMENT', 'JOINING_DATE', 'BLOOD_GROUP', 'VALID_TILL',
    'STAFF_PHONE', 'EMAIL', 'QUALIFICATION', 'STAFF_TYPE', 'DATE_OF_BIRTH', 'GENDER', 'EMERGENCY_CONTACT',
    'HOME_ADDRESS', 'SCHOOL_NAME', 'SCHOOL_ADDRESS', 'SCHOOL_PHONE', 'SESSION'],
}

export const ICON_LABELS: Record<NonNullable<CardLayer['icon']>, string> = {
  PHONE: 'Phone', PIN: 'Location', DROP: 'Blood drop', MAIL: 'Email', GLOBE: 'Website', STAR: 'Star',
}

export const TYPE_LABELS: Record<CardLayerType, string> = {
  TEXT: 'Text', FIELD: 'Detail', PHOTO: 'Photo', LOGO: 'Logo', SIGNATURE: "Principal's signature", RECT: 'Box',
  CIRCLE: 'Circle', LINE: 'Line', QR: 'QR code', BARCODE: 'Barcode', PICTURE: 'Own picture', BACK_PICTURE: 'Back picture',
  ICON: 'Icon',
}

let counter = 0
export function newId(): string {
  counter += 1
  return `d${Date.now().toString(36)}${counter}`
}

const BASE: Omit<CardLayer, 'id' | 'type' | 'name' | 'x' | 'y' | 'w' | 'h'> = {
  text: null, field: null, fill: null, stroke: null, strokeWidth: 0, radius: 0, size: 0, color: null, bold: false,
  align: 'LEFT', shape: null, hidden: false, locked: false, rotation: 0, italic: false, underline: false, font: null,
  icon: null,
}

/** A new item of this kind, centred on the card, at a size that reads well. */
export function newLayer(type: CardLayerType, card: CardLayout, extra: Partial<CardLayer> = {}): CardLayer {
  const sizes: Record<CardLayerType, [number, number]> = {
    TEXT: [36, 7], FIELD: [36, 6], PHOTO: [24, 30], LOGO: [12, 12], SIGNATURE: [22, 9], RECT: [30, 14], CIRCLE: [16, 16],
    LINE: [30, 0.6], QR: [16, 16], BARCODE: [36, 9], PICTURE: [card.widthMm, card.heightMm],
    BACK_PICTURE: [card.widthMm, card.heightMm], ICON: [6, 6],
  }
  const [w, h] = sizes[type]
  const centred = type === 'PICTURE' || type === 'BACK_PICTURE'
    ? { x: 0, y: 0 } : { x: round((card.widthMm - w) / 2), y: round((card.heightMm - h) / 2) }
  const looks: Partial<CardLayer> = {
    TEXT: { text: 'Your text', size: 9, color: '#111827' },
    FIELD: { field: 'NAME', size: 9, color: '#111827', bold: true },
    PHOTO: { stroke: '#0D2B54', strokeWidth: 0.4, radius: 2.5, shape: 'RECT' },
    RECT: { fill: '#0D2B54', radius: 1 },
    CIRCLE: { fill: '#F2B705' },
    LINE: { stroke: '#0D2B54', strokeWidth: 0.6 },
    ICON: { icon: 'STAR', fill: '#0D2B54' },
  }[type as string] ?? {}
  return { ...BASE, ...looks, ...extra, id: newId(), type, name: TYPE_LABELS[type], ...centred, w, h }
}

export function round(mm: number): number {
  return Math.round(mm * 10) / 10
}

/**
 * Snaps a box's left/centre/right and top/middle/bottom to the card's edges and middle when within SNAP_MM, and
 * otherwise to the nearest half millimetre. Returns the snapped position and the guide lines to show.
 */
export function snap(x: number, y: number, w: number, h: number, card: CardLayout): { x: number; y: number; guides: { v: number[]; h: number[] } } {
  const guides = { v: [] as number[], h: [] as number[] }
  const tryAxis = (pos: number, size: number, total: number, lines: number[]) => {
    for (const [edge, target] of [[0, 0], [size / 2, total / 2], [size, total]] as const) {
      if (Math.abs(pos + edge - target) <= SNAP_MM) {
        lines.push(target)
        return target - edge
      }
    }
    return Math.round(pos * 2) / 2
  }
  return { x: tryAxis(x, w, card.widthMm, guides.v), y: tryAxis(y, h, card.heightMm, guides.h), guides }
}

/** What a placeholder shows on the designer for each item, before the preview catches up. */
export function itemLabel(layer: CardLayer): string {
  if (layer.type === 'TEXT') return layer.text || 'Text'
  if (layer.type === 'FIELD') return FIELD_LABELS[layer.field ?? ''] ?? 'Detail'
  if (layer.type === 'ICON') return ICON_LABELS[layer.icon ?? 'STAR']
  return TYPE_LABELS[layer.type]
}

// My own picture keeps its own page: its name-on-the-picture options are not on the ribbon.
const READY_MADE = ['CLASSIC', 'MODERN_UPRIGHT', 'MODERN_SIDEWAYS']

/** A card the designer can draw again from its choices: one of the twenty templates, or a ready-made design. */
export function designable(base: string | null | undefined): boolean {
  return Boolean(base && (/^T\d\d$/.test(base) || READY_MADE.includes(base)))
}
