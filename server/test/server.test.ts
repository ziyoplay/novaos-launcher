import {test, type TestContext} from 'node:test'
import assert from 'node:assert/strict'
import {DatabaseSync} from 'node:sqlite'
import {randomUUID} from 'node:crypto'
import {mkdirSync,mkdtempSync,readdirSync,realpathSync,rmSync} from 'node:fs'
import {join,dirname} from 'node:path'
import {createServer} from '../src/app.ts'
import {deliver,kitchen,listen,press} from '../src/queue.ts'
import {kitchenOpen,type Device,type Hotel,type Room,type Order} from '../src/core.ts'

const info={androidSdk:32,androidVersion:'12',deviceOwner:true,model:'Living room'}
const clean={cleanup:{status:'clean'}}
const registration={action:'checkin',guest:'Test',language:'ru',checkoutDate:'2026-12-21',checkout:'11:30'}
async function fixture(t:TestContext) {
  let now=Date.now()
  mkdirSync('data',{recursive:true})
  const root=realpathSync('data')
  const dir=mkdtempSync(join(root,'novaos-test-'))
  const opts={dir,now:()=>now,demo:true,adminPassword:randomUUID(),receptionPassword:randomUUID()}
  const {app,s}=await createServer(opts)
  t.after(async()=>{
    await app.close()
    assert.equal(dirname(realpathSync(dir)),root)
    rmSync(dir,{recursive:true,maxRetries:3})
  })
  const room=(id='202')=>s.one<Room>('SELECT * FROM rooms WHERE number=?',id)!
  const api=(url:string,payload:object,key='')=>app.inject({method:'POST',url:'/api/'+url,payload,
    headers:{authorization:'Bearer '+key}})
  async function login(login='admin'){
    const cookies:Record<string,string>={}
    const get=async(url='/')=>{
      const page=await app.inject({url,cookies})
      for(const c of page.cookies) cookies[c.name]=c.value
      return page
    }
    const csrf=async(url='/')=>{
      const html=(await get(url)).body
      return html.match(/name="_csrf" value="([^"]+)"/)![1]
    }
    const send=async(url:string,data:Record<string,unknown>,token:string)=>{
      const payload=new URLSearchParams({_csrf:token,...data as Record<string,string>}).toString()
      return app.inject({method:'POST',url,cookies,payload,headers:{'content-type':'application/x-www-form-urlencoded'}})
    }
    const res=await send('/login',{login,password:login==='admin'?opts.adminPassword:opts.receptionPassword},await csrf('/login'))
    assert.equal(res.statusCode,303,res.body)
    for (const c of res.cookies) cookies[c.name]=c.value
    const token=await csrf()
    const post=(url:string,b:Record<string,unknown>)=>send(url,b,token)
    return {post,get,token,cookies}
  }
  async function connect(admin:Awaited<ReturnType<typeof login>>,room='202'){
    const {code,secret}=(await api('pair',{})).json()
    assert.match(code,/^\d{6}$/)
    assert.equal((await admin.post('/bind',{room,code})).statusCode,303)
    const claim=await api('pair/claim',{secret})
    assert.equal(claim.statusCode,200)
    const key=claim.json().token
    assert.ok(key?.length>=43)
    const sync=(extra={})=>api('tv/sync',{...info,...extra},key)
    const order=(extra={})=>api('tv/orders',{stayId:roomId(),id:'check-42',items:[{id:'1',quantity:2,price:1}],...extra},key)
    const roomId=()=>s.one<Room>('SELECT * FROM rooms WHERE number=?',room)!.stayId
    return {key,sync,order}
  }
  return {app,s,dir,opts,api,login,room,connect,advance:(ms:number)=>{now+=ms}}
}

test('Demo, roles, CSRF and Uzbek translation',async t=>{
  const {login,s,app}=await fixture(t)
  assert.equal(s.all('SELECT * FROM rooms').length,5)
  const desk=await login('reception')
  assert.equal((await desk.get('/hotel')).statusCode,403)
  assert.equal((await desk.get('/menu')).statusCode,403)
  for(const path of ['/category','/dish','/rooms','/hotel','/bind','/unlink','/staff','/content'])
    assert.equal((await desk.post(path,{name:'Bad'})).statusCode,403)
  assert.equal((await app.inject({method:'POST',url:'/room',cookies:desk.cookies,payload:{room:'101'}})).statusCode,403)
  assert.equal((await desk.post('/room',{room:'202',version:0,...registration})).statusCode,303)
  const admin=await login()
  assert.equal((await admin.post('/category',{name:'Десерты'})).statusCode,303)
  assert.match((await admin.get('/menu')).body,/Десерты/)
  admin.cookies.lang='uz'
  assert.match((await admin.get('/hotel')).body,/Mehmonxona/)
  assert.match((await admin.get('/')).body,/Televizorlar/)
  assert.equal((await desk.post('/logout',{})).statusCode,303)
  assert.equal((await desk.get()).statusCode,302)
})

test('A vacant room has a disabled message button and refuses direct messages from staff',async t=>{
  const {s,login}=await fixture(t)
  for (const user of ['reception','admin']) {
    const desk=await login(user)
    const card=(await desk.get()).body.split('id="room-202"')[1].split('</article>')[0]
    assert.match(card,/class="msg" disabled/)
    assert.doesNotMatch(card,/action" value="message"/)
    assert.equal((await desk.post('/room',{room:'202',version:0,action:'message',text:'Hello'})).statusCode,409)
  }
  assert.equal(s.all("SELECT * FROM messages WHERE room='202'").length,0)
})

test('Occupied rooms offer edit and checkout only. Forced check-in cannot replace a guest',async t=>{
  const {room,login}=await fixture(t)
  const desk=await login('reception')
  const before=room('101')
  const card=(await desk.get()).body.split('id="room-101"')[1].split('</article>')[0]
  assert.doesNotMatch(card,/Заезд|checkin/)
  assert.match(card,/action" value="edit"/)
  assert.match(card,/action" value="checkout"/)
  for (const confirm of ['','yes']) {
    assert.equal((await desk.post('/room',{...registration,room:'101',version:0,confirm})).statusCode,409)
    assert.deepEqual(room('101'),before)
  }
  assert.equal((await desk.post('/room',{room:'101',version:0,action:'checkout',confirm:'yes'})).statusCode,303)
  assert.equal((await desk.post('/room',{room:'101',version:1,...registration})).statusCode,303)
  assert.equal(room('101').guest,'Test')
})

test('Dates use hotel time, overdue remains occupied and requires explicit checkout',async t=>{
  const {room,login,advance,opts}=await fixture(t)
  const now=new Date(opts.now())
  advance(new Date(now.getFullYear()+1,11,20,10).getTime()-now.getTime())
  const checkoutDate=(now.getFullYear()+1)+'-12-21'
  const staff=await login('reception')
  const register=(date:string)=>staff.post('/room',{room:'202',version:0,...registration,checkoutDate:date,checkout:'12:00'})
  assert.equal((await register('2026-02-30')).statusCode,400)
  assert.equal((await register(checkoutDate)).statusCode,303)
  assert.match((await staff.get()).body,/Выезд 21 дек, 12:00/)
  advance(24*3600000)
  const morning=await login()
  const current=async()=> (await morning.get()).body.split('id="room-202"')[1].split('</article>')[0]
  assert.match(await current(),/сегодня/)
  assert.doesNotMatch(await current(),/просрочен/)
  advance(3*3600000)
  assert.match(await current(),/Выезд просрочен/)
  assert.equal(room().guest,'Test')
})

test('Checkout confirmation totals just this stay, detects new orders and retains history',async t=>{
  const {login,connect,s}=await fixture(t)
  const admin=await login()
  const tv=await connect(admin,'101')
  const output=async()=> (await admin.get()).body.split('id="out0"')[1].split('</dialog>')[0]
  assert.match(await output(),/Алина Каримова[\s\S]*Сырники × 2[\s\S]*Итого[\s\S]*104\s000/)
  const order=(await tv.order()).json()
  const end=(lastOrder:number,rejected=0)=>admin.post('/room',{room:'101',version:0,action:'checkout',confirm:'yes',lastOrder,rejected})
  assert.equal((await end(1)).statusCode,409)
  assert.match(await output(),/Итого[\s\S]*194\s000/)
  assert.equal((await end(order.order)).statusCode,303)
  assert.equal(s.all("SELECT * FROM orders WHERE room='101'").length,2)
  assert.equal((await admin.post('/room',{room:'101',version:1,...registration})).statusCode,303)
  assert.doesNotMatch(await output(),/Сырники|Омлет/)
})

test('Rate limits login and guessing pairing codes',async t=>{
  const {app,login}=await fixture(t)
  const admin=await login()
  for (let i=0;i<10;i++) await app.inject({method:'POST',url:'/login',payload:{}})
  assert.equal((await app.inject({method:'POST',url:'/login',payload:{}})).statusCode,429)
  for (let i=0;i<10;i++) await admin.post('/bind',{room:'202',code:'123456'})
  assert.equal((await admin.post('/bind',{room:'202',code:'123456'})).statusCode,429)
})

test('Hotel content, accounting exceptions, alarm hours and new room flow to TV',async t=>{
  const {login,connect}=await fixture(t)
  const admin=await login()
  assert.equal((await admin.post('/rooms',{number:'301A'})).statusCode,303)
  const tv=await connect(admin,'301A')
  const config={hotelName:'Nova <test>',receptionPhone:'555',security:'WPA',ssid:'Guest',
    wifiPassword:'hotel_wifi',city:'Tashkent',latitude:'41.3',longitude:'69.2',currency:'UZS',
    screensaverMinutes:'8',nightFrom:'22:30',nightTo:'06:00',kitchenFrom:'00:00',kitchenTo:'00:00',keepAccounts:'hotel@example.com\r\nroom@example.com'}
  assert.equal((await admin.post('/hotel',config)).statusCode,303)
  assert.equal((await admin.post('/hotel',{...config,latitude:100})).statusCode,400)
  for (const item of [
    {section:'city',title:'Park',distance:'500 m',description:'A walk',mapUrl:'https://example.org/map'},
    {section:'spa',title:'Pool',hours:'10–20',price:5000},
    {section:'today',title:'Concert',time:'19:30',place:'Lobby'}
  ]) assert.equal((await admin.post('/content',item)).statusCode,303)
  const result=(await tv.sync()).json()
  assert.equal(result.city.at(-1).mapUrl,'https://example.org/map')
  assert.equal(result.spa.at(-1).price,5000)
  assert.equal(result.today.at(-1).title,'Concert')
  assert.equal(result.nightFrom,'22:30')
  assert.equal(result.screensaverMinutes,8)
  assert.equal(result.roomNumber,'301A')
  assert.deepEqual(result.keepAccounts,['hotel@example.com','room@example.com'])
  assert.match((await admin.get()).body,/Nova &lt;test&gt;/)
})

test('Staff password changes invalidate active sessions and cannot remove own admin',async t=>{
  const {login,s}=await fixture(t)
  const admin=await login()
  const desk=await login('reception')
  const password=randomUUID()
  assert.equal((await admin.post('/staff',{id:2,login:'desk',role:'reception',password})).statusCode,303)
  assert.notEqual(s.one<{hash:string}>('SELECT hash FROM users WHERE id=2')!.hash,password)
  assert.equal((await desk.get()).statusCode,302)
  assert.equal((await admin.post('/staff',{id:1,remove:1})).statusCode,400)
  assert.equal((await admin.post('/staff',{login:'staff',role:'admin',password})).statusCode,303)
  assert.equal((await admin.post('/staff',{id:3,remove:1})).statusCode,303)
})

test('A code expires in 10 minutes, needs a separate claim secret, is single-use',async t=>{
  const {api,login,advance}=await fixture(t)
  const admin=await login()
  const p=(await api('pair',{})).json()
  assert.deepEqual((await api('pair/claim',{secret:p.secret})).json(),{pending:true})
  advance(600000)
  assert.equal((await admin.post('/bind',{code:p.code,room:'202'})).statusCode,400)
  assert.equal((await api('pair/claim',p)).statusCode,410)
  const q=(await api('pair',{})).json()
  assert.equal((await admin.post('/bind',{code:q.code,room:'202'})).statusCode,303)
  assert.equal((await admin.post('/bind',{code:q.code,room:'101'})).statusCode,400)
  assert.equal((await api('pair/claim',{secret:q.code})).statusCode,410)
  assert.equal((await api('pair/claim',q)).statusCode,200)
  assert.equal((await api('pair/claim',q)).statusCode,410)
})

test('TV cannot select another room or keep using a revoked token',async t=>{
  const {api,login,connect,s,room}=await fixture(t)
  const admin=await login()
  const a=await connect(admin,'101'),b=await connect(admin)
  const spoof=(await b.sync({room:'101',roomNumber:'101',stayId:room('101').stayId})).json()
  assert.equal(spoof.roomNumber,'202')
  assert.equal(spoof.guestName,'')
  assert.equal((await a.sync()).json().guestName,'Алина Каримова')
  assert.equal((await api('tv/sync',info)).statusCode,401)
  assert.equal((await b.order({stayId:room('101').stayId})).statusCode,409)
  const device=s.one<Device>("SELECT id FROM devices WHERE room='202'")!
  assert.equal((await admin.post('/unlink',{id:device.id})).statusCode,303)
  assert.equal((await b.sync()).statusCode,401)
  assert.equal((await b.order()).statusCode,401)
})

test('Both TVs must confirm current stay. Checkout clears messages and alarm, prevents stale writes',async t=>{
  const {s,api,login,room,connect,advance}=await fixture(t)
  const admin=await login()
  const a=await connect(admin),b=await connect(admin)
  const code=(await api('pair',{})).json().code
  assert.equal((await admin.post('/bind',{room:'202',code})).statusCode,409)
  const post=(params:object)=>admin.post('/room',{room:'202',version:room().version,...params})
  const stayId=room().stayId
  await post(registration)
  assert.equal(room().stayId,stayId)
  assert.equal((await post({...registration,action:'edit',language:'uz',checkout:'15:00'})).statusCode,303)
  assert.equal(room().stayId,stayId)
  await post({action:'message',text:'Hello'})
  const r=(await a.sync({stayId,...clean,alarmTime:'07:45'})).json()
  assert.equal(r.messages[0].text,'Hello')
  assert.equal((await a.sync({stayId,readThrough:r.messages[0].id})).json().readThrough,r.messages[0].id)
  assert.equal((await b.sync()).json().readThrough,0)
  const card=async()=> (await admin.get()).body.split('id="room-202"')[1].split('</article>')[0]
  assert.match(await card(),/Ждёт очистки/)
  assert.match(await card(),/07:45/)
  await b.sync({stayId,cleanup:{status:'clean',account:'Google'}})
  assert.match(await card(),/Не очищено: аккаунт Google/)
  assert.match(await card(),/вручную/)
  await a.sync({stayId,cleanup:{status:'failed',failedApps:['Netflix'],account:''}})
  await b.sync({stayId,...clean})
  assert.match(await card(),/Не очищено: Netflix/)
  await a.sync({stayId,...clean})
  await b.sync({stayId,...clean})
  assert.doesNotMatch(await card(),/Ждёт очистки|Не очищено/)
  assert.match(await card(),/Очищен/)
  advance(120001)
  assert.match(await card(),/Офлайн/)
  assert.equal((await post({action:'checkout'})).statusCode,400)
  assert.equal((await post({action:'checkout',confirm:'yes'})).statusCode,303)
  assert.notEqual(room().stayId,stayId)
  assert.equal((await a.sync({stayId,...clean,alarmTime:'07:45'})).json().messages.length,0)
  assert.equal(s.all("SELECT * FROM devices WHERE room='202' AND status='pending' AND alarm=''").length,2)
  assert.equal((await a.order({stayId})).statusCode,409)
  assert.equal((await post(registration)).statusCode,303)
  assert.equal((await post({...registration,version:0,confirm:'yes'})).statusCode,409)
  await a.sync({deviceOwner:false})
  await b.sync({androidSdk:27})
  assert.match(await card(),/Автоочистка недоступна/)
  assert.match(await card(),/Нужен Android 9/)
})

test('Server menu fixes prices and total, duplicate IDs yield one order. Sold out items blocked',async t=>{
  const {login,connect,s}=await fixture(t)
  const admin=await login(), tv=await connect(admin)
  const first=await tv.order({roomNumber:'101',total:1})
  assert.equal(first.statusCode,200,first.body)
  assert.equal(first.json().total,90000)
  assert.equal((await admin.post('/dish',{id:1,toggle:1})).statusCode,303)
  assert.deepEqual((await tv.order()).json(),first.json())
  assert.equal(s.all("SELECT * FROM orders WHERE room='202'").length,1)
  assert.equal((await tv.order({id:'second'})).statusCode,409)
  assert.equal((await tv.order({id:'bad',items:[{id:2,quantity:-1}]})).statusCode,400)
  assert.equal((await tv.sync()).json().roomService.categories[0].items[0].available,false)
  assert.match((await admin.get()).body,/Омлет с зеленью × 2/)
})

test('Orders survive offline queue, restart and delivery retry',async t=>{
  const {login,connect,s,advance,opts,app}=await fixture(t)
  const admin=await login(), tv=await connect(admin)
  await tv.order()
  await deliver(s,async()=>{throw Error('offline')})
  assert.equal(s.one<Order>("SELECT * FROM orders WHERE room='202'")?.attempts,1)
  await app.close()
  const restarted=await createServer(opts)
  try {
  const messages:string[]=[]
  const send=async(text:string)=>{messages.push(text); return 7}
  await deliver(restarted.s,send)
  assert.equal(messages.length,0)
  advance(5001)
  await deliver(restarted.s,send)
  await deliver(restarted.s,send)
  assert.equal(messages.length,1)
  assert.match(messages[0],/Номер 202[\s\S]+Омлет с зеленью × 2[\s\S]+90000 сум/)
  assert.equal(restarted.s.one<Order>("SELECT * FROM orders WHERE room='202'")?.delivery,'sent')
  } finally {
    await restarted.app.close()
  }
})

test('One valid SQLite snapshot per day',async t=>{
  const {dir,s,advance}=await fixture(t)
  await s.dailyBackup()
  await s.dailyBackup()
  // Opening the copy can also create -shm and -wal sidecars.
  const files=()=>readdirSync(join(dir,'backups')).filter(f=>f.endsWith('.sqlite'))
  assert.equal(files().length,1)
  const copy=new DatabaseSync(join(dir,'backups',files()[0]),{readOnly:true})
  assert.equal(copy.prepare('PRAGMA integrity_check').get()?.integrity_check,'ok')
  assert.equal(copy.prepare('SELECT count(*) n FROM rooms').get()?.n,5)
  copy.close()
  advance(86400000)
  await s.dailyBackup()
  assert.equal(files().length,2)
})

test('Photo upload validates MIME, bytes, size and requires authentication to read',async t=>{
  const {app,login,s}=await fixture(t)
  const admin=await login()
  const png=Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+a5lsAAAAASUVORK5CYII=','base64')
  const upload=async(file:Buffer,mime='image/png')=>{
    const fd=new FormData()
    for(const [key,value] of Object.entries({_csrf:admin.token,category:'1',name:'Test',price:'42'})) fd.set(key,value)
    fd.set('image',new Blob([file],{type:mime}),'test.png')
    const data=new Response(fd)
    return app.inject({method:'POST',url:'/dish',cookies:admin.cookies,
      headers:{'content-type':data.headers.get('content-type')!},payload:Buffer.from(await data.arrayBuffer())})
  }
  assert.equal((await upload(Buffer.from('<svg></svg>'))).statusCode,400)
  assert.equal((await upload(png,'image/jpeg')).statusCode,400)
  assert.equal((await upload(Buffer.alloc(5242881))).statusCode,413)
  const result=await upload(png)
  assert.equal(result.statusCode,303,result.body)
  const path=s.one<{image:string}>("SELECT image FROM dishes WHERE name='Test'")!.image
  assert.match(path,/^\/uploads\/.+\.png$/)
  assert.equal((await app.inject({url:path})).statusCode,401)
  assert.deepEqual((await admin.get(path)).rawPayload,png)
})

test('An order goes new, cooking, done, and only forward',async t=>{
  const {login,connect,s,advance}=await fixture(t)
  const admin=await login(), desk=await login('reception'), tv=await connect(admin,'101')
  const {order:id}=(await tv.order()).json()
  const act=(action:string)=>desk.post('/order',{id,action})
  const seen=async()=>(await tv.sync()).json().orders
  const card=async()=>(await desk.get()).body.split('id="room-101"')[1].split('</article>')[0]
  assert.deepEqual(await seen(),[{id,status:'new',due:null}])
  for (const label of ['20','30','45','60 мин','Отклонить']) assert.match(await card(),new RegExp('>'+label+'</button>'))
  assert.equal((await act('done')).statusCode,409)
  assert.equal((await act('25')).statusCode,400)
  const due=s.one<{now:number}>('SELECT created now FROM orders WHERE id=?',id)!.now+30*60000
  assert.equal((await act('30')).statusCode,303)
  assert.deepEqual(await seen(),[{id,status:'cooking',due}])
  // The same press again is harmless. A different answer is refused and changes nothing.
  advance(60000)
  assert.equal((await act('30')).statusCode,303)
  assert.equal((await act('45')).statusCode,409)
  assert.equal((await act('rejected')).statusCode,409)
  assert.deepEqual(await seen(),[{id,status:'cooking',due}])
  assert.match(await card(),/value="done"/)
  assert.equal((await act('done')).statusCode,303)
  assert.equal((await act('done')).statusCode,303)
  assert.equal((await act('20')).statusCode,409)
  assert.equal((await seen())[0].status,'done')
  advance(1800001)
  assert.deepEqual(await seen(),[])
})

test('Order buttons need a staff session and CSRF. A TV sees the orders of its own stay only',async t=>{
  const {app,login,connect,s,room}=await fixture(t)
  const admin=await login(), desk=await login('reception')
  const tv=await connect(admin,'101'), other=await connect(admin,'202')
  const {order:id}=(await tv.order()).json()
  const status=()=>s.one<Order>('SELECT * FROM orders WHERE id=?',id)!.status
  const payload=new URLSearchParams({id:String(id),action:'20'}).toString()
  const headers={'content-type':'application/x-www-form-urlencoded'}
  assert.equal((await app.inject({method:'POST',url:'/order',payload,headers})).statusCode,401)
  assert.equal((await app.inject({method:'POST',url:'/order',payload,headers:{...headers,authorization:'Bearer '+tv.key}})).statusCode,401)
  assert.equal((await app.inject({method:'POST',url:'/order',payload,headers,cookies:desk.cookies})).statusCode,403)
  assert.equal(status(),'new')
  assert.deepEqual((await other.sync()).json().orders,[])
  assert.equal((await desk.post('/order',{id:999,action:'20'})).statusCode,404)
  assert.equal((await admin.post('/order',{id,action:'20'})).statusCode,303)
  assert.equal(status(),'cooking')
  // After checkout the next guest does not see it, and the kitchen is not asked to cook a new one.
  const late=(await tv.order({id:'late'})).json().order
  assert.equal((await desk.post('/room',{room:'101',version:room('101').version,action:'checkout',confirm:'yes'})).statusCode,303)
  assert.deepEqual((await tv.sync()).json().orders,[])
  assert.equal((await desk.post('/order',{id:late,action:'20'})).statusCode,409)
})

test('Rejected orders leave the total. Checkout warns about undelivered ones and notices a rejection',async t=>{
  const {login,connect,s,room}=await fixture(t)
  const admin=await login(), tv=await connect(admin,'101')
  const dialog=async()=>(await admin.get()).body.split('id="out0"')[1].split('</dialog>')[0]
  const end=(lastOrder:number,rejected:number)=>admin.post('/room',{room:'101',version:0,action:'checkout',confirm:'yes',lastOrder,rejected})
  assert.doesNotMatch(await dialog(),/недоставленный/)
  const id=(await tv.order()).json().order
  assert.match(await dialog(),/Есть недоставленный заказ[\s\S]*ждёт ответа кухни[\s\S]*Итого[\s\S]*194\s000/)
  assert.equal((await admin.post('/order',{id,action:'rejected'})).statusCode,303)
  const html=await dialog()
  assert.match(html,/отклонён[\s\S]*Итого[\s\S]*104\s000/)
  assert.doesNotMatch(html,/недоставленный|194\s000/)
  assert.equal((await end(id,0)).statusCode,409)
  assert.equal(room('101').guest,'Алина Каримова')
  assert.equal((await end(id,1)).statusCode,303)
  assert.equal(s.all("SELECT * FROM orders WHERE room='101'").length,2)
})

test('An order without an answer for five minutes raises the alarm until it is answered',async t=>{
  const {login,connect,advance}=await fixture(t)
  const admin=await login(), tv=await connect(admin)
  const id=(await tv.order()).json().order
  const alarm=async()=>(await admin.get()).body.match(/<div id="late"[^>]*>([\s\S]*?)<\/div>/)![1]
  advance(299999)
  assert.equal(await alarm(),'')
  advance(1)
  assert.match(await alarm(),/202[\s\S]*кухня не ответила[\s\S]*5 мин/)
  await admin.post('/order',{id,action:'45'})
  assert.equal(await alarm(),'')
})

test('Kitchen hours: menu stays visible, the server refuses orders, a resent order is still recognised',async t=>{
  const at=(hour:number,minute=0)=>new Date(2026,0,5,hour,minute).getTime()
  const open=(kitchenFrom:string,kitchenTo:string,now:number)=>kitchenOpen({kitchenFrom,kitchenTo} as Hotel,now)
  assert.deepEqual([at(6,59),at(7),at(22,59),at(23)].map(x=>open('07:00','23:00',x)),[false,true,true,false])
  assert.deepEqual([at(17,59),at(18),at(1,59),at(2)].map(x=>open('18:00','02:00',x)),[false,true,true,false])
  assert.deepEqual([at(0),at(12)].map(x=>open('00:00','00:00',x)),[true,true])

  const {login,connect,s,opts,advance}=await fixture(t)
  const admin=await login(), tv=await connect(admin)
  const noon=new Date(opts.now())
  noon.setDate(noon.getDate()+1)
  noon.setHours(12,0,0,0)
  advance(noon.getTime()-opts.now())
  const day=await login()
  const first=(await tv.order()).json()
  assert.equal((await day.post('/hotel',{hotelName:'H',receptionPhone:'100',security:'nopass',city:'T',latitude:'41',longitude:'69',
    currency:'UZS',screensaverMinutes:5,nightFrom:'23:00',nightTo:'07:00',kitchenFrom:'13:00',kitchenTo:'22:00'})).statusCode,303)
  const closed=(await tv.sync()).json()
  assert.equal(closed.kitchenOpen,false)
  assert.equal(closed.kitchenFrom,'13:00')
  assert.ok(closed.roomService.categories[0].items.length)
  assert.equal((await tv.order({id:'closed'})).statusCode,409)
  assert.deepEqual((await tv.order()).json(),first)
  assert.equal(s.all("SELECT * FROM orders WHERE room='202'").length,1)
  advance(3600000)
  assert.equal((await tv.sync()).json().kitchenOpen,true)
  assert.equal((await tv.order({id:'open'})).statusCode,200)
})

test('Menu translations are saved and sent to the TV. The kitchen gets Russian names',async t=>{
  const {login,connect,s}=await fixture(t)
  const admin=await login(), tv=await connect(admin)
  assert.equal((await admin.post('/category',{id:1,name:'Завтраки',nameUz:'Nonushta',nameEn:''})).statusCode,303)
  assert.equal((await admin.post('/dish',{id:1,category:1,name:'Омлет',nameUz:'Omlet',nameEn:'Omelette',
    description:'Три яйца',descriptionUz:'',descriptionEn:'Three eggs',price:45000})).statusCode,303)
  const category=(await tv.sync()).json().roomService.categories[0]
  assert.deepEqual([category.name,category.nameUz,category.nameEn],['Завтраки','Nonushta',''])
  const dish=category.items[0]
  assert.deepEqual([dish.nameUz,dish.nameEn,dish.descriptionUz,dish.descriptionEn],['Omlet','Omelette','','Three eggs'])
  assert.equal((await admin.post('/dish',{id:1,category:1,name:'',nameUz:'Omlet',price:1})).statusCode,400)
  await tv.order()
  assert.match(s.one<Order>("SELECT * FROM orders WHERE room='202'")!.lines,/"Омлет"/)
})

test('Telegram: buttons, presses from the kitchen group only, repeats, and answers given in the panel',async t=>{
  const {login,connect,s}=await fixture(t)
  const admin=await login(), tv=await connect(admin,'101')
  const id=(await tv.order()).json().order
  const opts={dir:'',demo:false,botToken:'test',chatId:'-100'}
  const calls:{method:string,body:Record<string,any>}[]=[]
  const updates:object[][]=[]
  const stop=new AbortController()
  let edit=200
  t.mock.method(globalThis,'fetch',async(url:string,init:RequestInit)=>{
    const method=url.split('/').at(-1)!, body=JSON.parse(String(init.body))
    calls.push({method,body})
    if (method==='editMessageText' && edit!==200) return new Response('{"ok":false}',{status:edit})
    if (method==='getUpdates' && !updates.length) {
      stop.abort()
      throw Error('stopped')
    }
    return Response.json({ok:true,result:method==='getUpdates'?updates.shift():method==='sendMessage'?{message_id:55}:true})
  })
  const last=(method:string)=>calls.filter(c=>c.method===method).at(-1)!.body
  const state=()=>s.one<Order>('SELECT * FROM orders WHERE id=?',id)!
  const send=kitchen(opts)
  await deliver(s,send)
  const rows=last('sendMessage').reply_markup.inline_keyboard
  assert.deepEqual(rows.map((r:{text:string}[])=>r.map(b=>b.text)),[['20','30','45','60 мин'],['Отклонить']])
  assert.equal(state().message,55)

  const query=(data:string,chat=-100,message_id=55)=>({id:'q',data,message:{message_id,chat:{id:chat}}})
  assert.equal(press(s,opts,query(`30:${id}`,-200)),'Нет доступа')
  assert.equal(press(s,opts,{id:'q',data:`30:${id}`}),'Нет доступа')
  assert.equal(press(s,opts,query(`30:${id}`,-100,54)),'Заказ не найден')
  assert.equal(press(s,opts,query('30:1')),'Заказ не найден')
  assert.equal(press(s,opts,query('junk')),'Заказ не найден')
  assert.equal(state().status,'new')

  // Two presses in one batch, then a restart that gets the same batch again.
  const batch=[{update_id:8,callback_query:query(`30:${id}`)},{update_id:9,callback_query:query(`45:${id}`)}]
  updates.push(batch,batch)
  await listen(s,opts,stop.signal)
  assert.equal(last('getUpdates').offset,10)
  assert.deepEqual(last('getUpdates').allowed_updates,['callback_query'])
  const replies=calls.filter(c=>c.method==='answerCallbackQuery').map(c=>c.body.text)
  assert.match(replies[0],/^Принято: готовим/)
  assert.ok(replies.slice(1).every(x=>/^Уже отмечено: готовим/.test(x)),replies.join())
  assert.equal(state().due!-state().changed,30*60000)

  edit=500
  await deliver(s,send)
  assert.equal(state().shown,'new')
  s.run('UPDATE orders SET nextTry=0')
  edit=200
  await deliver(s,send)
  assert.equal(last('editMessageText').message_id,55)
  assert.deepEqual(last('editMessageText').reply_markup.inline_keyboard,[[{text:'Доставлено',callback_data:`done:${id}`}]])

  // Delivered in the panel: the kitchen message loses its buttons. A deleted message is not retried.
  assert.equal((await admin.post('/order',{id,action:'done'})).statusCode,303)
  edit=400
  await deliver(s,send)
  assert.deepEqual(last('editMessageText').reply_markup.inline_keyboard,[])
  const count=calls.length
  await deliver(s,send)
  assert.equal(calls.length,count)
})

test('An old database keeps its menu and orders. Old orders raise no alarm',async t=>{
  const {s,app,opts,dir}=await fixture(t)
  await app.close()
  const old=new DatabaseSync(join(dir,'novaos.sqlite'))
  for (const [table,columns] of Object.entries({categories:['nameUz','nameEn'],dishes:['nameUz','nameEn','descriptionUz','descriptionEn'],
    orders:['status','due','changed','message','shown']}))
    for (const column of columns) old.exec(`ALTER TABLE ${table} DROP COLUMN ${column}`)
  old.exec("UPDATE hotel SET config=json_remove(config,'$.kitchenFrom','$.kitchenTo')")
  old.exec("UPDATE orders SET created=created-86400000")
  old.exec("INSERT INTO orders(room,stayId,clientId,lines,total,created) SELECT room,stayId,'waiting',lines,total,created FROM orders")
  const before={dishes:old.prepare('SELECT * FROM dishes').all(),orders:old.prepare('SELECT * FROM orders').all()}
  old.close()
  const next=await createServer(opts)
  try {
    const rows=next.s.all<Order>('SELECT * FROM orders ORDER BY id')
    assert.deepEqual(rows.map(o=>o.status),['done','new'])
    before.orders.forEach((o,i)=>assert.deepEqual({...rows[i],...o},{...rows[i]}))
    const dishes=next.s.all<Record<string,unknown>>('SELECT * FROM dishes')
    before.dishes.forEach((d,i)=>assert.deepEqual({...dishes[i],...d},{...dishes[i]}))
    assert.equal(dishes[0].nameUz,'')
    assert.equal(kitchenOpen(next.s.config(),opts.now()),true)
  } finally {
    await next.app.close()
  }
})
