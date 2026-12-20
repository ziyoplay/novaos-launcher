import { setTimeout as sleep } from 'node:timers/promises'
import type { Store } from './db.ts'
import { check, type Line, type Options, type Order } from './core.ts'
import { locale, orderStatus } from './view.ts'

export const minutes = ['20','30','45','60']

// One step forward only, so a second press or a slower colleague changes nothing. Returns the order as it is now.
export function answer(s: Store, id: number, action: unknown) {
  check(typeof action==='string' && (minutes.includes(action) || action==='rejected' || action==='done'))
  const cooking = minutes.includes(action)
  // Nobody should start cooking for a guest who has checked out.
  const changed = s.run(`UPDATE orders SET status=?,due=coalesce(?,due),changed=? WHERE id=? AND status=?
    AND (?=0 OR EXISTS(SELECT 1 FROM rooms WHERE rooms.stayId=orders.stayId))`,
    cooking?'cooking':action, cooking?s.now()+Number(action)*60000:null, s.now(), id,
    action==='done'?'cooking':'new', Number(cooking)).changes>0
  const order = s.one<Order>('SELECT * FROM orders WHERE id=?',id)
  check(order,404)
  return {order, changed}
}

export function kitchenText(o: Order) {
  const lines: Line[] = JSON.parse(o.lines)
  return [`Заказ №${o.id} · Номер ${o.room}`, ...lines.map(l=>`${l.name} × ${l.quantity} — ${l.price*l.quantity}`),
    `Итого ${o.total} ${o.currency}`,new Date(o.created).toLocaleString('ru-RU'),
    'Статус: '+orderStatus(locale(false),o)].join('\n')
}

type Button = {text: string, callback_data: string}
export function kitchenButtons(o: Order): Button[][] {
  const button = (text: string, action: string) => ({text,callback_data:action+':'+o.id})
  if (o.status==='new') return [minutes.map(m=>button(m==='60'?'60 мин':m,m)),[button('Отклонить','rejected')]]
  return o.status==='cooking' ? [[button('Доставлено','done')]] : []
}

class TelegramError extends Error {
  status: number
  constructor(status: number) {
    super('Telegram unavailable')
    this.status = status
  }
}
async function telegram(opts: Options, method: string, body: object, signal = AbortSignal.timeout(10000)) {
  const response = await fetch('https://api.telegram.org/bot'+opts.botToken+'/'+method,{
    method:'POST', headers:{'content-type':'application/json'}, redirect:'error', body:JSON.stringify(body), signal
  })
  if (!response.ok) throw new TelegramError(response.status)
  return (await response.json() as {result:unknown}).result
}

/** Sends a new kitchen message or rewrites `message`. Resolves to the message id; the console has none. */
export type Send = (text: string, buttons: Button[][], message: number|null) => Promise<number|null>

export function kitchen(opts: Options): Send {
  if (!opts.botToken) return async text => { console.log(text); return null }
  if (!opts.chatId) throw Error('Set TELEGRAM_CHAT_ID')
  return async (text, buttons, message) => {
    const body = {chat_id:opts.chatId, text, reply_markup:{inline_keyboard:buttons}}
    if (message===null) return (await telegram(opts,'sendMessage',body) as {message_id:number}).message_id
    try {
      await telegram(opts,'editMessageText',{...body,message_id:message})
    } catch (err) {
      // 400: the message was deleted or already says this. Trying again would never help.
      if (!(err instanceof TelegramError && err.status===400)) throw err
    }
    return message
  }
}

// New orders, and those whose status has changed since their kitchen message was written.
export async function deliver(s: Store, send: Send, consoleOnly=false) {
  for (const order of s.all<Order>(`SELECT * FROM orders WHERE (delivery='pending' OR (message IS NOT NULL AND shown<>status))
      AND nextTry<=? ORDER BY id LIMIT 20`,s.now())) {
    let message: number|null
    try {
      message = await send(kitchenText(order),kitchenButtons(order),order.message)
    } catch {
      const wait = Math.min(300000,5000*2**order.attempts)
      s.run('UPDATE orders SET attempts=attempts+1,nextTry=? WHERE id=?',s.now()+wait,order.id)
      continue
    }
    s.run('UPDATE orders SET delivery=?,message=?,shown=?,attempts=0,nextTry=0 WHERE id=?',
      consoleOnly?'console':'sent',message,order.status,order.id)
  }
}

type Press = {id: string, data?: string, message?: {message_id: number, chat: {id: number}}}
/** A button press from the kitchen group. Returns the words Telegram shows to whoever pressed. */
export function press(s: Store, opts: Options, q: Press) {
  if (!q.message || String(q.message.chat.id)!==opts.chatId?.trim()) return 'Нет доступа'
  const [,action,id] = q.data?.match(/^(\w+):(\d{1,15})$/) ?? []
  // It must be the message sent for this order: after a backup is restored, order numbers repeat.
  if (!id || !s.one('SELECT 1 FROM orders WHERE id=? AND message=?',Number(id),q.message.message_id)) return 'Заказ не найден'
  const {order,changed} = answer(s,Number(id),action)
  if (!changed && order.status==='new') return 'Гость уже выехал'
  return (changed?'Принято: ':'Уже отмечено: ')+orderStatus(locale(false),order)
}

/** Long polling, so the hotel server needs no public address. Runs until `stop`. */
export async function listen(s: Store, opts: Options, stop: AbortSignal) {
  let offset = 0, online = true
  while (!stop.aborted) {
    try {
      const updates = await telegram(opts,'getUpdates',{offset,timeout:25,allowed_updates:['callback_query']},
        AbortSignal.any([stop,AbortSignal.timeout(40000)])) as {update_id:number,callback_query?:Press}[]
      online = true
      for (const {update_id,callback_query:q} of updates) {
        offset = update_id+1
        if (!q) continue
        let text = 'Ошибка. Нажмите ещё раз.'
        try { text = press(s,opts,q) } catch { console.error('Ошибка кнопки заказа') }
        // Only the pop-up: if it is lost or too late, the message itself still gets the new status.
        await telegram(opts,'answerCallbackQuery',{callback_query_id:q.id,text}).catch(()=>{})
      }
    } catch {
      if (stop.aborted) return
      if (online) console.error('Telegram недоступен, кнопки кухни пока не работают. Повторяем.')
      online = false
      await sleep(5000,undefined,{signal:stop}).catch(()=>{})
    }
  }
}
