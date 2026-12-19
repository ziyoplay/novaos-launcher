import Fastify, {type FastifyRequest, type FastifyReply} from 'fastify'
import cookie from '@fastify/cookie'
import multipart from '@fastify/multipart'
import csrf from '@fastify/csrf-protection'
import rateLimit from '@fastify/rate-limit'
import {existsSync,createReadStream} from 'node:fs'
import {join} from 'node:path'
import {fileURLToPath} from 'node:url'
import {check,token,str,digest,fields,matches,Problem,type Options,type User} from './core.ts'
import {Store} from './db.ts'
import {tvRoutes,identify} from './tv.ts'
import {roomRoutes} from './rooms.ts'
import {adminRoutes,validatePhoto,photoLimit} from './admin.ts'
import {doc,esc,View,locale} from './view.ts'
import {dashboard} from './dashboard.ts'
import {menu,hotel} from './settings.ts'

declare module 'fastify' {
  interface FastifyRequest { staff:User|null }
}

export async function createServer(opts:Options) {
  const s=new Store(opts)
  await s.init(opts)
  const app=Fastify({bodyLimit:65536,requestTimeout:30000})
  app.addHook('onClose',async()=>s.db.close())
  app.decorateRequest('staff',null)
  await app.register(cookie,{secret:token()})
  await app.register(rateLimit,{global:false})
  const cookieOptions = {path:'/',httpOnly:true,sameSite:'strict'} as const
  await app.register(csrf,{cookieOpts:{...cookieOptions,signed:true}})
  app.addHook('onRequest',async(r,p)=>{
    p.headers({'X-Content-Type-Options':'nosniff','Cache-Control':'no-store','Referrer-Policy':'no-referrer',
      'Content-Security-Policy':"default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'; object-src 'none'"})
    if (r.cookies.sid) r.staff=s.one<User>(`SELECT u.id,u.login,u.role FROM users u JOIN sessions a ON u.id=a.user
      WHERE a.hash=? AND a.expires>?`,digest(r.cookies.sid),s.now())??null
  })
  app.setErrorHandler((error,r,p)=>{
    const e=error as Error & {statusCode?:number}
    const dup=e.message?.includes('UNIQUE constraint failed')
    const status=dup?409:(e.statusCode??500)
    const uz=r.cookies.lang==='uz',t=locale(uz)
    const messages:Record<number,string>={
      400:t('Проверьте данные формы','Ma’lumotlarni tekshiring'),
      401:t('Войдите в панель','Panelga kiring'),403:t('Нет доступа или форма устарела','Ruxsat yo‘q yoki forma eskirgan'),
      404:t('Запись не найдена','Yozuv topilmadi'),409:t('Такая запись уже есть','Bunday yozuv allaqachon bor'),
      413:t('Слишком большой файл. Максимум 5 МБ.','Fayl juda katta. 5 MB gacha.'),
      429:t('Слишком много попыток. Повторите позже.','Urinishlar juda ko‘p. Keyinroq urinib ko‘ring.')}
    const message=e instanceof Problem?(uz?e.uz:e.message):messages[status]??t('Ошибка сервера','Server xatosi')
    if(status>=500) console.error(e.name,e.message)
    p.code(status)
    if(r.url.startsWith('/api/')) return p.send({error:status,message})
    p.type('text/html').send(doc(uz,'NovaOS',`<main class="error"><h2>${status}</h2><p>${esc(message)}</p>
      <a class="button primary" href="/">${t('Вернуться в панель','Panelga qaytish')}</a></main>`))
  })
  const pub=fileURLToPath(new URL('../public/',import.meta.url))
  for(const [file,type] of Object.entries({'style.css':'text/css','ui.js':'text/javascript','mark.svg':'image/svg+xml',
    'evening.svg':'image/svg+xml','fonts/inter_400.ttf':'font/ttf','fonts/inter_600.ttf':'font/ttf','fonts/manrope_700.ttf':'font/ttf'})) {
    app.get('/'+file,async(_r,p)=>p.header('Cache-Control','public, max-age=3600').type(type).send(createReadStream(join(pub,file))))
  }
  app.get<{Params:{name:string}}>('/uploads/:name',async(r,p)=>{
    check(r.staff||identify(s,r),401)
    const file=r.params.name
    check(/^[a-f0-9-]{36}\.(png|jpg)$/.test(file),404)
    const path=join(s.dir,'uploads',file)
    check(existsSync(path),404)
    return p.type(file.endsWith('.png')?'image/png':'image/jpeg').send(createReadStream(path))
  })
  tvRoutes(app,s)
  if (opts.demo && !opts.botToken) app.get('/api/demo', async()=>({simulation:true}))
  function view(r:FastifyRequest,p:FastifyReply) {
    p.type('text/html; charset=utf-8')
    return new View(r.cookies.lang==='uz',p.generateCsrf(),r.staff??undefined)
  }
  function page(r:FastifyRequest,p:FastifyReply,path:string,render:(s:Store,v:View)=>string) {
    const v=view(r,p)
    const ok=(r.query as {ok?:string}).ok
    return v.page(path,s.config().hotelName,render(s,v),typeof ok==='string'?ok:'',opts.demo)
  }
  await app.register(async web=>{
    web.addContentTypeParser('application/x-www-form-urlencoded',{parseAs:'string'},(_r,body,done)=>{
      done(null,Object.fromEntries(new URLSearchParams(String(body))))
    })
    web.addHook('preHandler',(r,p,next)=>r.method==='POST'?web.csrfProtection(r,p,next):next())
    web.get('/login',async(r,p)=>r.staff?p.redirect('/'):view(r,p).login(s.config().hotelName,opts.demo))
    web.post('/language',async(r,p)=>{
      const to=fields(r).to
      check(to==='/'||to==='/login'||to==='/menu'||to==='/hotel')
      return p.setCookie('lang',r.cookies.lang==='uz'?'ru':'uz',{...cookieOptions,maxAge:31536000}).redirect(to,303)
    })
    web.post('/login',{config:{rateLimit:{max:8,timeWindow:60000}}},async(r,p)=>{
      const b=fields(r)
      const user=s.one<User & {hash:string}>('SELECT * FROM users WHERE login=?',str(b,'login',48))
      check(typeof b.password==='string' && b.password.length<=256)
      const valid=await matches(b.password,user?.hash??'empty')
      if(!user || !valid || !s.one('SELECT 1 FROM users WHERE id=? AND hash=?',user.id,user.hash)) {
        p.code(401)
        return view(r,p).login(s.config().hotelName,opts.demo,true)
      }
      const key=token(), age=12*3600
      s.run('DELETE FROM sessions WHERE expires<=? OR hash=?',s.now(),digest(r.cookies.sid??''))
      s.run('INSERT INTO sessions VALUES (?,?,?)',digest(key),user.id,s.now()+age*1000)
      p.clearCookie('_csrf',{path:'/'})
      return p.setCookie('sid',key,{...cookieOptions,maxAge:age}).redirect('/',303)
    })
    await web.register(async desk=>{
      desk.addHook('onRequest',async(r,p)=>{
        if(!r.staff) {
          if(r.method==='GET' || r.method==='HEAD') return p.redirect('/login')
          check(false,401)
        }
      })
      desk.get('/',async(r,p)=>page(r,p,'/',dashboard))
      desk.post('/logout',async(r,p)=>{
        s.run('DELETE FROM sessions WHERE hash=?',digest(r.cookies.sid!))
        return p.clearCookie('sid',{path:'/'}).clearCookie('_csrf',{path:'/'}).redirect('/login',303)
      })
      roomRoutes(desk,s)
      await desk.register(async admin=>{
        admin.addHook('onRequest',async r=>{check(r.staff?.role==='admin',403,'Нет доступа','Ruxsat yo‘q')})
        await admin.register(multipart,{attachFieldsToBody:'keyValues',
          limits:{files:2,fileSize:photoLimit,fields:32,fieldSize:8192,parts:36},
          async onFile(file){
            const buf=await file.toBuffer()
            if(buf.length) validatePhoto(buf,file.mimetype)
            file.value=buf
          }})
        admin.get('/menu',async(r,p)=>page(r,p,'/menu',menu))
        admin.get('/hotel',async(r,p)=>page(r,p,'/hotel',hotel))
        adminRoutes(admin,s)
      })
    })
  })
  return {app,s}
}
