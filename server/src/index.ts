import {resolve} from 'node:path'
import {createServer} from './app.ts'
import {deliver,kitchen,listen} from './queue.ts'

const env=process.env
const opts={
  dir:resolve(env.DATA_DIR||'data'),demo:env.DEMO==='true',
  adminPassword:env.ADMIN_PASSWORD,receptionPassword:env.RECEPTION_PASSWORD,
  botToken:env.TELEGRAM_BOT_TOKEN,chatId:env.TELEGRAM_CHAT_ID
}
const send=kitchen(opts)
const {app,s}=await createServer(opts)
const host=env.HOST||'127.0.0.1',port=Number(env.PORT||3000)
await app.listen({port,host})
console.log('NovaOS  http://localhost:'+port+'  ('+host+')')
if(!opts.botToken) console.log('Telegram выключен. Заказы выводятся в эту консоль.')

let stopping=false
let worker:Promise<void>|undefined,copy:Promise<void>|undefined
function tick() {
  if(!worker && !stopping) worker=deliver(s,send,!opts.botToken)
    .catch(()=>console.error('Ошибка очереди заказов')).finally(()=>{worker=undefined})
}
function snapshot() {
  if(!copy && !stopping) copy=s.dailyBackup()
    .catch(()=>console.error('Ошибка резервного копирования')).finally(()=>{copy=undefined})
}
tick()
snapshot()
const stopped=new AbortController()
const buttons=opts.botToken?listen(s,opts,stopped.signal):undefined
const jobs=[setInterval(tick,2000),setInterval(snapshot,60000)]
async function stop() {
  if(stopping) return
  stopping=true
  jobs.forEach(clearInterval)
  stopped.abort()
  await Promise.all([worker,copy,buttons])
  await app.close()
}
process.on('SIGINT',stop)
process.on('SIGTERM',stop)
