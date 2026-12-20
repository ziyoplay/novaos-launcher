import {setTimeout as sleep} from 'node:timers/promises'
import {randomUUID} from 'node:crypto'
import {createInterface} from 'node:readline'

if (!(await fetch('http://127.0.0.1:3000/api/demo')).ok) {
  throw Error('Имитатор работает только в локальном деморежиме без Telegram')
}
const api = async(path,body,token)=>{
  const headers={'content-type':'application/json'}
  if (token) headers.authorization='Bearer '+token
  const res=await fetch('http://127.0.0.1:3000/api/'+path,{method:'POST',headers,body:JSON.stringify(body)})
  if (!res.ok) throw Error('HTTP '+res.status)
  return res.json()
}
const {code,secret}=await api('pair',{})
console.log('Демо-ТВ · введите код',code,'на странице «Гостиница» → «Привязка ТВ». Срок — 10 минут.')
let claim
do {
  await sleep(2000)
  claim=await api('pair/claim',{secret})
} while(claim.pending)
const {token,roomNumber}=claim
console.log('Номер',roomNumber,'· Enter — тестовый заказ первого доступного блюда. Ctrl+C — выход.')
let stayId, state, lastMessage=0
const statuses=new Map()
async function sync() {
  const info={model:'NovaOS Simulator',androidSdk:33,androidVersion:'13',deviceOwner:true}
  state=await api('tv/sync',{...info,stayId,cleanup:{status:'clean'}},token)
  if (stayId!==state.stayId) {
    stayId=state.stayId
    state=await api('tv/sync',{...info,stayId,cleanup:{status:'clean'}},token)
  }
  for (const msg of state.messages.slice().reverse()) if (msg.id>lastMessage) {
    console.log('Сообщение:',msg.text)
    lastMessage=msg.id
  }
  for (const o of state.orders) if (statuses.get(o.id)!==o.status) {
    console.log('Заказ №'+o.id+':',o.status,o.due?new Date(o.due).toLocaleTimeString('ru-RU'):'')
    statuses.set(o.id,o.status)
  }
}
await sync()
console.log('Гость:',state.guestName || '—')
setInterval(()=>sync().catch(err=>console.error(err.message)),15000)
createInterface({input:process.stdin}).on('line',async()=>{
  try {
    await sync()
    const dish=state.roomService.categories.flatMap(c=>c.items).find(d=>d.available)
    if (!dish) return console.log('Нет доступных блюд')
    console.log(dish.name,await api('tv/orders',{stayId,id:randomUUID(),items:[{id:dish.id,quantity:1}]},token))
  } catch(err) { console.error(err.message) }
})
