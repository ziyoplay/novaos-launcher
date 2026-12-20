import { randomInt } from 'node:crypto'
import type { FastifyInstance, FastifyRequest } from 'fastify'
import { check, digest, fields, kitchenOpen, num, str, time, token, type Device, type Room, type Category,
  type Dish, type Fields, type Line, type Order } from './core.ts'
import type { Store } from './db.ts'

export function identify(s: Store, r: FastifyRequest) {
  const key = r.headers.authorization?.match(/^Bearer ([\w-]{43})$/)?.[1]
  return key && s.one<Device>('SELECT * FROM devices WHERE hash=?',digest(key))
}

export function bind(s: Store, b: Fields) {
  const number = str(b,'room',20)
  const code = str(b,'code',6)
  s.transaction(() => {
    check(s.one('SELECT 1 FROM rooms WHERE number=?',number),404)
    const now = s.now()
    const used = s.one<{n:number}>(`SELECT (SELECT count(*) FROM devices WHERE room=?) +
      (SELECT count(*) FROM pairs WHERE room=? AND expires>?) AS n`,number,number,now)!
    check(used.n < 2,409,'В номере уже два ТВ','Xonada ikkita TV bor')
    check(s.run('UPDATE pairs SET room=? WHERE code=? AND expires>? AND room IS NULL',number,code,now).changes,
      400,'Код неверен, уже использован или истёк','Kod noto‘g‘ri, ishlatilgan yoki muddati tugagan')
  })
}

export function tvRoutes(app: FastifyInstance, s: Store) {
  app.post('/api/pair', {config:{rateLimit:{max:20,timeWindow:60000}}}, async () => {
    const now = s.now(), secret = token(), expires = now + 600000
    s.run('DELETE FROM pairs WHERE expires<=?',now)
    let code: string
    do { code = randomInt(1000000).toString().padStart(6,'0') }
    while (s.one('SELECT 1 FROM pairs WHERE code=?',code))
    s.run('INSERT INTO pairs(code,secret,expires) VALUES(?,?,?)',code,digest(secret),expires)
    return {code,secret,expires}
  })
  app.post('/api/pair/claim', {config:{rateLimit:{max:120,timeWindow:60000}}}, async r => {
    const hash = digest(str(fields(r),'secret',64))
    return s.transaction(() => {
      const pair = s.one<{room:string|null}>('SELECT room FROM pairs WHERE secret=? AND expires>?',hash,s.now())
      check(pair,410)
      if (!pair.room) return {pending:true}
      const key = token()
      s.run('INSERT INTO devices(room,hash,lastSeen) VALUES(?,?,?)',pair.room,digest(key),s.now())
      s.run('DELETE FROM pairs WHERE secret=?',hash)
      return {token:key,roomNumber:pair.room}
    })
  })
  app.post('/api/tv/sync',async r => {
    const tv = identify(s,r)
    check(tv,401)
    const b = fields(r)
    const room = s.one<Room>('SELECT * FROM rooms WHERE number=?',tv.room)!
    report(s,tv,room,b)
    const hotel = s.config()
    const categories = s.all<Category>('SELECT * FROM categories ORDER BY id')
    const dishes = s.all<Dish>('SELECT * FROM dishes ORDER BY id')
    const messages = s.all<{id:number,text:string,created:number}>(
      'SELECT id,text,created FROM messages WHERE room=? AND stayId=? ORDER BY id DESC',room.number,room.stayId)
    // An order leaves the screen by itself: half an hour after it is closed, or an hour past its time if nobody closed it.
    const orders = s.all(`SELECT id,status,due FROM orders WHERE room=? AND stayId=?
      AND (status='new' OR (status='cooking' AND due>?) OR (status IN ('done','rejected') AND changed>?)) ORDER BY id DESC LIMIT 3`,
      room.number,room.stayId,s.now()-3600000,s.now()-1800000)
    return {
      ...hotel, roomNumber:room.number, stayId:room.stayId, guestName:room.guest, language:room.language,
      kitchenOpen:kitchenOpen(hotel,s.now()), orders,
      checkoutTime:room.checkout, checkoutDate:room.checkoutDate, messages, readThrough:tv.readThrough, serverTime:s.now(),
      roomService:{currency:hotel.currency,categories:categories.map(c=>({...c,
        items:dishes.filter(d=>d.category===c.id).map(d=>({...d,id:String(d.id),available:Boolean(d.available)}))}))}
    }
  })
  app.post('/api/tv/orders',async r => {
    const tv = identify(s,r)
    check(tv,401)
    const b = fields(r)
    return s.transaction(() => {
      const room = s.one<Room>('SELECT * FROM rooms WHERE number=?',tv.room)!
      const clientId = str(b,'id',100)
      check(room.stayId === b.stayId,409)
      const old = s.one<Order>('SELECT * FROM orders WHERE room=? AND stayId=? AND clientId=?',tv.room,room.stayId,clientId)
      if (old) return {id:clientId,order:old.id,total:old.total,currency:old.currency}
      const hotel = s.config()
      check(kitchenOpen(hotel,s.now()),409,'Кухня закрыта','Oshxona yopiq')
      check(Array.isArray(b.items) && b.items.length > 0 && b.items.length <= 25)
      const lines: Line[] = []
      for (const row of b.items) {
        check(row && typeof row==='object')
        const id = num(row,'id')
        check(!lines.some(l=>l.id===id))
        const dish = s.one<Dish>('SELECT * FROM dishes WHERE id=?',id)
        check(dish?.available,409,'Блюдо недоступно','Taom mavjud emas')
        lines.push({id,name:dish.name,quantity:num(row,'quantity',99),price:dish.price})
      }
      const total = lines.reduce((sum,l)=>sum+l.quantity*l.price,0)
      const currency = hotel.currency
      const order = s.run(`INSERT INTO orders(room,stayId,clientId,lines,total,currency,created,changed)
        VALUES(?,?,?,?,?,?,?,?)`,room.number,room.stayId,clientId,JSON.stringify(lines),total,currency,s.now(),s.now())
      s.run('UPDATE devices SET lastSeen=? WHERE id=?',s.now(),tv.id)
      return {id:clientId,order:Number(order.lastInsertRowid),total,currency}
    })
  })
}

// Only a report for the current stay can finish cleaning, mark messages read or set an alarm.
function report(s: Store, tv: Device, room: Room, b: Fields) {
  const sdk = num(b,'androidSdk',999)
  const android = str(b,'androidVersion',20)
  const model = str(b,'model',100,true)
  check(typeof b.deviceOwner==='boolean')
  if (b.stayId === room.stayId) {
    if (b.cleanup !== undefined) {
      const c = b.cleanup as Fields
      check(c && typeof c==='object' && ['clean','failed','pending'].includes(String(c.status)))
      const failed = c.failedApps ?? []
      check(Array.isArray(failed) && failed.length<=500 && failed.every(x=>typeof x==='string' && x.trim() && x.length<=120))
      const account = str(c,'account',30,true)
      check(['','Google','other','unverified'].includes(account))
      tv.failed = JSON.stringify(failed)
      tv.account = account
      tv.status = account || failed.length || c.status==='failed' ? 'failed' : c.status==='clean'?'clean':'pending'
    }
    if (b.alarmTime !== undefined) tv.alarm = b.alarmTime===null || b.alarmTime==='' ? '' : time(b,'alarmTime')
    if (b.readThrough !== undefined) {
      const id = num(b,'readThrough',Number.MAX_SAFE_INTEGER,0)
      if (s.one('SELECT 1 FROM messages WHERE room=? AND stayId=? AND id=?',tv.room,room.stayId,id))
        tv.readThrough = Math.max(tv.readThrough,id)
    }
  }
  if (!b.deviceOwner || sdk<28) tv.status = 'unavailable'
  else if (tv.status==='unavailable') tv.status = 'pending'
  s.run(`UPDATE devices SET lastSeen=?,model=?,sdk=?,android=?,owner=?,status=?,failed=?,account=?,alarm=?,readThrough=?
    WHERE id=?`,s.now(),model,sdk,android,Number(b.deviceOwner),tv.status,tv.failed,tv.account,tv.alarm,tv.readThrough,tv.id)
}
