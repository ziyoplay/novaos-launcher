import {randomUUID} from 'node:crypto'
import type { FastifyInstance } from 'fastify'
import type {Store} from './db.ts'
import {answer} from './queue.ts'
import {check, departureDay, fields, languages, num, str, time, type Room} from './core.ts'

function checkout(s: Store, room: Room) {
  s.run("UPDATE rooms SET guest='',checkout='',checkoutDate='',language='ru',stayId=?,version=version+1 WHERE number=?",randomUUID(),room.number)
  s.run(`UPDATE devices SET status=CASE WHEN owner=0 OR sdk<28 THEN 'unavailable' ELSE 'pending' END,
    failed='[]',account='',alarm='',readThrough=0 WHERE room=?`,room.number)
  s.run('DELETE FROM messages WHERE room=?',room.number)
}

export function roomRoutes(app: FastifyInstance, s: Store) {
  app.post('/order',async (r,p)=>{
    const b = fields(r)
    const {order,changed} = answer(s,num(b,'id'),b.action)
    // The same button twice is fine. An answer other than the one already given is not.
    const same = order.status===b.action || (order.status==='cooking' && order.due===order.changed+Number(b.action)*60000)
    check(changed || same,409,'Статус заказа уже изменился. Обновите страницу.','Buyurtma holati allaqachon o‘zgargan. Sahifani yangilang.')
    return p.redirect('/?ok=order#room-'+encodeURIComponent(order.room),303)
  })
  app.post('/room',async (r,p)=>{
    const b = fields(r), number = str(b,'room',20)
    const action = b.action
    check(action==='message' || action==='checkout' || action==='checkin' || action==='edit')
    s.transaction(()=>{
      const room = s.one<Room>('SELECT * FROM rooms WHERE number=?',number)
      check(room,404)
      check(room.version===num(b,'version',Number.MAX_SAFE_INTEGER,0),409,
        'Данные номера изменились. Обновите страницу.','Xona ma’lumotlari o‘zgardi. Sahifani yangilang.')
      if (action==='message') {
        check(room.guest,409,'В свободный номер нельзя отправить сообщение','Bo‘sh xonaga xabar yuborib bo‘lmaydi')
        s.run('INSERT INTO messages(room,stayId,text,created) VALUES(?,?,?,?)',number,room.stayId,str(b,'text',1000),s.now())
        return
      }
      if (action==='checkout') {
        check(room.guest,409)
        check(b.confirm==='yes')
        if (b.lastOrder!==undefined) {
          // A new order or a rejection changes the total that was on the screen.
          const now=s.one<{id:number,rejected:number}>(`SELECT coalesce(max(id),0) id, count(*) FILTER (WHERE status='rejected') rejected
            FROM orders WHERE room=? AND stayId=?`,number,room.stayId)!
          const max=Number.MAX_SAFE_INTEGER
          check(now.id===num(b,'lastOrder',max,0) && now.rejected===num(b,'rejected',max,0),409,
            'Заказы изменились. Проверьте сумму перед выездом.','Buyurtmalar o‘zgardi. Chiqishdan oldin summani tekshiring.')
        }
        checkout(s,room)
        return
      }
      if (action==='edit') check(room.guest)
      if (action==='checkin') check(!room.guest,409,'Номер занят. Сначала оформите выезд.','Xona band. Avval chiqishni rasmiylashtiring.')
      const language=str(b,'language',2)
      check(Object.hasOwn(languages,language))
      s.run('UPDATE rooms SET guest=?,language=?,checkout=?,checkoutDate=?,version=version+1 WHERE number=?',
        str(b,'guest'),language,time(b,'checkout'),departureDay(b),number)
    })
    return p.redirect('/?ok='+action+'#room-'+encodeURIComponent(number),303)
  })
}
