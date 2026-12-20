import {randomUUID} from 'node:crypto'
import {writeFileSync} from 'node:fs'
import {join} from 'node:path'
import type { FastifyInstance } from 'fastify'
import {check, fields, link, num, passwordHash, str, time, type Dish, type Entry, type Fields} from './core.ts'
import type {Store} from './db.ts'
import {bind} from './tv.ts'

export const photoLimit = 5*1024*1024
export function validatePhoto(data: Buffer, mime: string) {
  const png = data.length>=45 && data.subarray(0,8).toString('hex')==='89504e470d0a1a0a'
    && data.toString('ascii',12,16)==='IHDR' && data.subarray(-8).toString('hex')==='49454e44ae426082'
  const jpg = data.length>=40 && data.subarray(0,3).toString('hex')==='ffd8ff' && data.readUInt16BE(data.length-2)===0xffd9
  check(data.length<=photoLimit && ((png && mime==='image/png')||(jpg && mime==='image/jpeg')),400,
    'Загрузите файл PNG или JPEG до 5 МБ','5 MB gacha PNG yoki JPEG fayl yuklang')
  return png?'png':'jpg'
}

function image(s: Store,b: Fields,key: string,old='') {
  const file = b[key]
  if (!file) return b['remove_'+key] ? '' : old
  check(Buffer.isBuffer(file))
  if (!file.length) return b['remove_'+key] ? '' : old
  const ext = validatePhoto(file,file[0]===137?'image/png':'image/jpeg')
  const name = randomUUID()+'.'+ext
  writeFileSync(join(s.dir,'uploads',name),file,{flag:'wx'})
  return '/uploads/'+name
}

function coordinate(b:Fields,key:string,max:number) {
  const n = Number(str(b,key,25))
  check(Number.isFinite(n) && Math.abs(n)<=max)
  return n
}

export function adminRoutes(app:FastifyInstance,s:Store) {
  app.post('/bind',{config:{rateLimit:{max:10,timeWindow:600000}}},async (r,p)=>{
    bind(s,fields(r))
    return p.redirect('/hotel?ok=pair#pair',303)
  })
  app.post('/unlink',async (r,p)=>{
    check(s.run('DELETE FROM devices WHERE id=?',num(fields(r),'id')).changes,404)
    return p.redirect('/hotel?ok=unlink#pair',303)
  })
  app.post('/rooms',async (r,p)=>{
    const number = str(fields(r),'number',20)
    check(/^[\p{L}\d-]+$/u.test(number))
    s.run('INSERT INTO rooms(number,stayId) VALUES(?,?)',number,randomUUID())
    return p.redirect('/hotel?ok=save#pair',303)
  })
  app.post('/hotel',async (r,p)=>{
    const b=fields(r), h=s.config()
    h.hotelName = str(b,'hotelName')
    h.receptionPhone = str(b,'receptionPhone',40)
    h.wifi.ssid = str(b,'ssid',64,true)
    h.wifi.security = str(b,'security')
    check(['WPA','WEP','nopass'].includes(h.wifi.security))
    h.wifi.password = h.wifi.security==='nopass'?'':String(b.wifiPassword??'')
    check(h.wifi.security==='nopass' || (h.wifi.password.length>0 && h.wifi.password.length<=128))
    h.weather = {city:str(b,'city'),latitude:coordinate(b,'latitude',90),longitude:coordinate(b,'longitude',180)}
    h.playlistUrl = link(b,'playlistUrl',true)
    h.epgUrl = link(b,'epgUrl',true)
    h.currency = str(b,'currency',10)
    h.screensaverMinutes = num(b,'screensaverMinutes',1440)
    h.nightFrom = time(b,'nightFrom')
    h.nightTo = time(b,'nightTo')
    h.kitchenFrom = time(b,'kitchenFrom')
    h.kitchenTo = time(b,'kitchenTo')
    h.keepAccounts = str(b,'keepAccounts',4000,true).split(/[\n,]/).map(x=>x.trim()).filter(Boolean)
    h.logo = image(s,b,'logo',h.logo)
    h.background = image(s,b,'background',h.background)
    s.save(h)
    return p.redirect('/hotel?ok=save',303)
  })
  app.post('/content',async (r,p)=>{
    const b=fields(r), h=s.config()
    const section = b.section
    check(section==='spa'||section==='city'||section==='today')
    const items = h[section], id = str(b,'id',40,true)
    const old = items.find(x=>x.id===id)
    check(!id || old,404)
    if (b.remove) {
      check(old)
      items.splice(items.indexOf(old),1)
    } else {
      const item:Entry = {id:id||randomUUID(),title:str(b,'title')}
      if (section==='today') {
        item.time=str(b,'time',60)
        item.place=str(b,'place')
      } else if (section==='spa') {
        item.hours=str(b,'hours')
        item.price=num(b,'price',1000000000,0)
        item.image=image(s,b,'image',old?.image)
      } else {
        item.description=str(b,'description',1000)
        item.distance=str(b,'distance',60)
        item.mapUrl=link(b,'mapUrl')
      }
      if (old) items[items.indexOf(old)]=item
      else items.push(item)
    }
    s.save(h)
    return p.redirect('/hotel?ok=save#'+section,303)
  })
  app.post('/category',async (r,p)=>{
    const b = fields(r)
    const names = () => [str(b,'name'),str(b,'nameUz',120,true),str(b,'nameEn',120,true)]
    if (!b.id) s.run('INSERT INTO categories(name,nameUz,nameEn) VALUES(?,?,?)',...names())
    else if (b.remove) {
      check(!s.one('SELECT 1 FROM dishes WHERE category=?',num(b,'id')),409,
        'Сначала перенесите или удалите блюда','Avval taomlarni ko‘chiring yoki o‘chiring')
      s.run('DELETE FROM categories WHERE id=?',num(b,'id'))
    } else check(s.run('UPDATE categories SET name=?,nameUz=?,nameEn=? WHERE id=?',...names(),num(b,'id')).changes,404)
    return p.redirect('/menu?ok=save',303)
  })
  app.post('/dish',async (r,p)=>{
    const b=fields(r)
    const old = b.id?s.one<Dish>('SELECT * FROM dishes WHERE id=?',num(b,'id')):undefined
    check(!b.id || old,404)
    if (b.remove && old) s.run('DELETE FROM dishes WHERE id=?',old.id)
    else if (b.toggle && old) s.run('UPDATE dishes SET available=1-available WHERE id=?',old.id)
    else {
      const cat = num(b,'category')
      check(s.one('SELECT 1 FROM categories WHERE id=?',cat))
      const values = [cat,str(b,'name',100),str(b,'nameUz',100,true),str(b,'nameEn',100,true),
        str(b,'description',500,true),str(b,'descriptionUz',500,true),str(b,'descriptionEn',500,true),num(b,'price',1000000000,0),b.unavailable?0:1,
        image(s,b,'image',old?.image)]
      if (old) s.run(`UPDATE dishes SET category=?,name=?,nameUz=?,nameEn=?,description=?,descriptionUz=?,descriptionEn=?,
        price=?,available=?,image=? WHERE id=?`,...values,old.id)
      else s.run(`INSERT INTO dishes(category,name,nameUz,nameEn,description,descriptionUz,descriptionEn,price,available,image)
        VALUES(?,?,?,?,?,?,?,?,?,?)`,...values)
    }
    return p.redirect('/menu?ok=save',303)
  })
  app.post('/staff',async (r,p)=>{
    const b=fields(r)
    const id = b.id ? num(b,'id') : 0
    const me = r.staff!
    if (id) check(s.one('SELECT id FROM users WHERE id=?',id),404)
    if (b.remove) {
      check(id && me.id!==id)
      s.run('DELETE FROM users WHERE id=?',id)
    } else {
      const login = str(b,'login',48)
      check(/^[a-z0-9._-]+$/i.test(login),400,'Для логина используйте латиницу и цифры','Login uchun lotin harflari va raqamlardan foydalaning')
      const role = b.role
      check((role==='admin'||role==='reception') && (me.id!==id||role==='admin'))
      const password = b.password
      check((id && !password) || (typeof password==='string' && password.length>=12 && password.length<=256),400,
        'Пароль должен содержать от 12 до 256 символов','Parol 12 dan 256 tagacha belgi bo‘lishi kerak')
      const hash = password ? await passwordHash(String(password)):null
      if (id) {
        s.run('UPDATE users SET login=?,role=?,hash=coalesce(?,hash) WHERE id=?',login,role,hash,id)
        s.run('DELETE FROM sessions WHERE user=?',id)
      } else s.run('INSERT INTO users(login,role,hash) VALUES(?,?,?)',login,role,hash)
    }
    return p.redirect('/hotel?ok=save#staff',303)
  })
}
