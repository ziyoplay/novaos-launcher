import { randomBytes, createHash, scrypt, timingSafeEqual } from 'node:crypto'
import type { FastifyRequest } from 'fastify'

export const token = () => randomBytes(32).toString('base64url')
export const digest = (value: string) => createHash('sha256').update(value).digest('hex')
export const languages = {ru:'Русский', en:'English', uz:"O'zbekcha", kk:'Қазақша', tr:'Türkçe', de:'Deutsch', zh:'中文', ar:'العربية'}

export async function passwordHash(password: string, salt = token()) {
  const key = await new Promise<Buffer>((resolve, reject) =>
    scrypt(password, salt, 64, { N: 65536, r: 8, p: 2, maxmem: 96 * 1024 * 1024 },
      (error, result) => error ? reject(error) : resolve(result)))
  return salt + '.' + key.toString('hex')
}

export async function matches(password: string, stored: string) {
  const candidate = await passwordHash(password, stored.split('.')[0])
  return stored.length === candidate.length && timingSafeEqual(Buffer.from(candidate), Buffer.from(stored))
}

export class Problem extends Error {
  statusCode: number
  uz: string
  constructor(status: number, ru: string, uz: string) {
    super(ru)
    this.statusCode = status
    this.uz = uz
  }
}
export function check(ok: unknown, status = 400, ru = 'Проверьте поля формы', uz = 'Maydonlarni tekshiring'): asserts ok {
  if (!ok) throw new Problem(status, ru, uz)
}
export type Fields = Record<string, unknown>
export function fields(r: FastifyRequest): Fields {
  check(r.body && typeof r.body === 'object' && !Array.isArray(r.body))
  return r.body as Fields
}
export function str(b: Fields, key: string, max = 120, optional = false) {
  const value = b[key] ?? ''
  check(typeof value === 'string' && value.length <= max && (optional || value.trim()) && !value.includes('\0'))
  return value.trim()
}
export function num(b: Fields, key: string, max = 1000000000, min = 1) {
  const v = b[key]
  check(typeof v === 'number' || (typeof v === 'string' && /^\d+$/.test(v)))
  const n = Number(v)
  check(Number.isSafeInteger(n) && n >= min && n <= max)
  return n
}
export function time(b: Fields, key: string) {
  const s = str(b,key,5)
  check(/^([01]\d|2[0-3]):[0-5]\d$/.test(s))
  return s
}
export function link(b: Fields, key: string, optional = false) {
  const value = str(b,key,2048,optional)
  if (!value) return ''
  check(URL.canParse(value) && ['https:', 'http:'].includes(new URL(value).protocol))
  return value
}
export type User = { id: number, login: string, role: 'admin'|'reception' }
export type Room = { number: string, stayId: string, guest: string, language: string, checkoutDate: string, checkout: string, version: number }

// The hotel computer's time zone is shared by the desk and all browsers.
export function hotelDay(now:number,offset=0) {
  const d=new Date(now)
  d.setDate(d.getDate()+offset)
  return [d.getFullYear(),String(d.getMonth()+1).padStart(2,'0'),String(d.getDate()).padStart(2,'0')].join('-')
}

// Hotel time. The hours may cross midnight; equal times mean round the clock.
export function kitchenOpen(h:Hotel,at:number) {
  const d=new Date(at), now=String(d.getHours()).padStart(2,'0')+':'+String(d.getMinutes()).padStart(2,'0')
  return h.kitchenFrom<h.kitchenTo ? now>=h.kitchenFrom && now<h.kitchenTo : now>=h.kitchenFrom || now<h.kitchenTo
}

export function departureDay(b:Fields) {
  const date=str(b,'checkoutDate',10)
  const parsed=new Date(date+'T00:00:00Z')
  check(/^\d{4}-\d\d-\d\d$/.test(date) && Number.isFinite(parsed.getTime()) && parsed.toISOString().slice(0,10)===date,
    400,'Проверьте дату выезда','Chiqish sanasini tekshiring')
  return date
}
export type Device = { id: number, room: string, model: string, sdk: number|null, android: string,
  owner: number|null, lastSeen: number, status: 'pending'|'clean'|'failed'|'unavailable', failed: string,
  account: string, alarm: string, readThrough: number, demo: number }
// name and description are Russian. Where a translation is empty the TV shows the Russian text.
export type Category = {id: number, name: string, nameUz: string, nameEn: string}
export type Dish = {id: number, category: number, name: string, nameUz: string, nameEn: string,
  description: string, descriptionUz: string, descriptionEn: string, price: number, available: number, image: string}
export type Entry = {id: string, title: string, time?: string, place?: string, price?: number, hours?: string,
  image?: string, description?: string, distance?: string, mapUrl?: string}
export type Hotel = {
  hotelName: string, logo: string, background: string, receptionPhone: string, wifi: {ssid:string,password:string,security:string},
  weather: {city:string,latitude:number,longitude:number}, playlistUrl: string, epgUrl: string, currency: string,
  screensaverMinutes: number, nightFrom: string, nightTo: string, kitchenFrom: string, kitchenTo: string, keepAccounts: string[],
  spa: Entry[], city: Entry[], today: Entry[]
}
export type Order = { id: number, room: string, stayId: string, clientId: string, lines: string, total: number,
  currency: string, created: number, attempts: number, delivery: 'pending'|'sent'|'console',
  status: 'new'|'cooking'|'done'|'rejected', due: number|null, changed: number,
  // The Telegram message of the order and the status that message shows.
  message: number|null, shown: string }
export type Line = { id: number, name: string, quantity: number, price: number }
export type Options = {
  dir: string, demo: boolean, adminPassword?: string, receptionPassword?: string,
  botToken?: string, chatId?: string, now?: () => number
}
