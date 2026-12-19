import type { Store } from './db.ts'
import type { Line, Options, Order } from './core.ts'

export function kitchenText(o: Order) {
  const lines: Line[] = JSON.parse(o.lines)
  return [`Заказ №${o.id} · Номер ${o.room}`, ...lines.map(l=>`${l.name} × ${l.quantity} — ${l.price*l.quantity}`),
    `Итого ${o.total} ${o.currency}`,new Date(o.created).toLocaleString('ru-RU')].join('\n')
}

export function kitchen(opts: Options) {
  if (!opts.botToken) return async (text: string) => { console.log(text) }
  if (!opts.chatId) throw Error('Set TELEGRAM_CHAT_ID')
  return async (text: string) => {
    const response = await fetch('https://api.telegram.org/bot'+opts.botToken+'/sendMessage',{
      method:'POST', headers:{'content-type':'application/json'}, redirect:'error',
      body:JSON.stringify({chat_id:opts.chatId, text}), signal:AbortSignal.timeout(10000)
    })
    if (!response.ok || !(await response.json() as {ok:boolean}).ok) throw Error('Telegram unavailable')
  }
}

export async function deliver(s: Store, send: (message:string)=>Promise<void>, consoleOnly=false) {
  for (const order of s.all<Order>("SELECT * FROM orders WHERE delivery='pending' AND nextTry<=? ORDER BY id LIMIT 20",s.now())) {
    try {
      await send(kitchenText(order))
    } catch {
      const wait = Math.min(300000,5000*2**order.attempts)
      s.run('UPDATE orders SET attempts=attempts+1,nextTry=? WHERE id=?',s.now()+wait,order.id)
      continue
    }
    s.run('UPDATE orders SET delivery=? WHERE id=?',consoleOnly?'console':'sent',order.id)
  }
}
