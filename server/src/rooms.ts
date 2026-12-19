import {randomUUID} from 'node:crypto'
import type { FastifyInstance } from 'fastify'
import type {Store} from './db.ts'
import {check, departureDay, fields, languages, num, str, time, type Room} from './core.ts'

function checkout(s: Store, room: Room) {
  s.run("UPDATE rooms SET guest='',checkout='',checkoutDate='',language='ru',stayId=?,version=version+1 WHERE number=?",randomUUID(),room.number)
  s.run(`UPDATE devices SET status=CASE WHEN owner=0 OR sdk<28 THEN 'unavailable' ELSE 'pending' END,
    failed='[]',account='',alarm='',readThrough=0 WHERE room=?`,room.number)
  s.run('DELETE FROM messages WHERE room=?',room.number)
}

export function roomRoutes(app: FastifyInstance, s: Store) {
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
          const latest=s.one<{id:number}>('SELECT max(id) id FROM orders WHERE room=? AND stayId=?',number,room.stayId)
          check((latest?.id??0)===num(b,'lastOrder',Number.MAX_SAFE_INTEGER,0),409,
            'Появился новый заказ. Проверьте сумму перед выездом.','Yangi buyurtma bor. Chiqishdan oldin summani tekshiring.')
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
