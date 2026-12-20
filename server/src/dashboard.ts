import {icon, esc, open, money, input, area, hidden, orderStatus, select, type View} from './view.ts'
import {hotelDay, languages, type Room, type Device, type Order, type Line} from './core.ts'
import type {Store} from './db.ts'
import {minutes} from './queue.ts'

const unanswered = (o:Order,now:number)=>o.status==='new' && now-o.created>=300000

function status(v:View,tvs:Device[]) {
  const t=v.t
  if (!tvs.length) return ['muted',t('ТВ не привязан','TV ulanmagan')]
  const failures = new Set<string>()
  for (const d of tvs) {
    if (d.account==='Google') failures.add(t('аккаунт Google','Google hisobi'))
    else if (d.account) failures.add(t('аккаунт','hisob'))
    for (const name of JSON.parse(d.failed)) failures.add(esc(name))
  }
  if (tvs.some(d=>d.status==='failed') || failures.size)
    return ['bad',t('Не очищено','Tozalanmadi')+(failures.size?': '+[...failures].join(', '):'')]
  if (tvs.some(d=>d.status==='unavailable')) return ['warn',t('Автоочистка недоступна','Avtomatik tozalash ishlamaydi')]
  if (tvs.some(d=>d.status!=='clean')) return ['warn',t('Ждёт очистки','Tozalash kutilmoqda')]
  return ['good',t('Очищен','Tozalandi')]
}

export function deviceDetails(v:View,d:Device,now:number,manage=false) {
  const t=v.t, [cls,label]=status(v,[d])
  return `<div class="device">
    <b>${icon('tv')} TV ${d.id} · ${esc(d.model)} ${d.demo?t('(демо)','(demo)'):''}</b>
    <small>${now-d.lastSeen<=120000?t('Онлайн','Onlayn'):t('Офлайн','Oflayn')} · ${new Date(d.lastSeen).toLocaleString(v.uz?'uz-UZ':'ru-RU')}</small>
    <small>Android ${esc(d.android)||'—'} · API ${d.sdk??'—'} · Device Owner ${d.owner===null?'—':d.owner?t('есть','bor'):t('нет','yo‘q')}</small>
    ${d.sdk && d.sdk<28?'<span class="bad">'+t('Нужен Android 9 или новее','Android 9 yoki yangiroq versiya kerak')+'</span>':''}
    <span class="${cls}">${label}</span>
    ${d.alarm?'<span>'+icon('bell')+' '+d.alarm+'</span>':''}
    ${d.account?'<p>'+t('Удалите аккаунт гостя вручную в настройках ТВ.','TV sozlamalaridan mehmon hisobini qo‘lda o‘chiring.')+'</p>':''}
    ${manage?v.form('unlink',hidden('id',d.id)+`<button class="danger" data-confirm="${t('Отвязать ТВ и отозвать токен?','TV uzilsin va token bekor qilinsinmi?')}">${t('Отвязать','Uzish')}</button>`):''}
  </div>`
}

function departure(v:View,room:Room,now:number) {
  const t=v.t, day=room.checkoutDate
  if (!day) return `<span class="warn">${t('Уточните дату выезда','Chiqish sanasini kiriting')} · ${esc(room.checkout)}</span>`
  const [year,month,date]=day.split('-').map(Number)
  const [hour,minute]=room.checkout.split(':').map(Number)
  const today=day===hotelDay(now)
  const overdue=new Date(year,month-1,date,hour,minute).getTime()<now
  const name=new Intl.DateTimeFormat(v.uz?'uz-UZ':'ru-RU',{month:'short',day:'numeric'})
    .format(new Date(year,month-1,date)).replace(/\.$/,'')
  return `<span class="departure ${today?'today':''} ${overdue?'late':''}">${icon('clock')}
    ${t('Выезд','Chiqish')} ${name}, ${esc(room.checkout)}${today?' · '+t('сегодня','bugun'):''}</span>
    ${overdue?'<strong class="overdue">'+t('Выезд просрочен','Chiqish vaqti o‘tgan')+'</strong>':''}`
}

function bill(v:View,orders:Order[],currency:string) {
  const totals=new Map<string,number>()
  const rows=orders.map(o=>{
    const rejected=o.status==='rejected'
    if (!rejected) totals.set(o.currency,(totals.get(o.currency)??0)+o.total)
    const items=(JSON.parse(o.lines) as Line[]).map(l=>esc(l.name)+' × '+l.quantity).join(', ')
    return `<li><span>№ ${o.id} · ${items}${rejected?' · '+orderStatus(v.t,o):''}</span><b>${rejected?'—':money(o.total,o.currency)}</b></li>`
  })
  if (!totals.size) totals.set(currency,0)
  return `<section class="bill"><ul>${rows.join('')||'<li>'+v.t('Заказов нет','Buyurtmalar yo‘q')+'</li>'}</ul>
    <div><b>${v.t('Итого','Jami')}</b><b>${[...totals].map(([unit,n])=>money(n,unit)).join(' + ')}</b></div></section>`
}

function guestForms(v:View,room:Room,idx:number,list:Order[],now:number,currency:string) {
  const t=v.t, suffix=' · № '+esc(room.number), edit=Boolean(room.guest)
  const form=(action:string,body:string)=>v.form('room',hidden('room',room.number)+hidden('version',room.version)+hidden('action',action)+body,'stack')
  const action=edit?'edit':'checkin'
  const title=edit?t('Данные гостя','Mehmon ma’lumotlari'):t('Заезд','Kirish')
  const registration=v.dialog(action+idx,title+suffix,form(action,
    input(t('Имя гостя','Mehmon ismi'),'guest',room.guest)+
    select(t('Язык','Til'),'language',languages,room.language)+
    input(t('Дата выезда','Chiqish sanasi'),'checkoutDate',edit?room.checkoutDate:hotelDay(now,1),'date')+
    input(t('Время выезда','Chiqish vaqti'),'checkout',edit?room.checkout:'12:00','time')+
    v.submit(edit?undefined:t('Оформить заезд','Kirishni tasdiqlash'))))
  if (!edit) return registration
  const current=list.filter(o=>o.stayId===room.stayId)
  const waiting=current.filter(o=>o.status==='new' || o.status==='cooking')
  return registration+
    v.dialog('msg'+idx,t('Сообщение','Xabar')+suffix,form('message',
      area(t('Текст для телевизоров номера','Xonadagi TV uchun xabar'),'text')+
      v.submit(icon('send')+t('Отправить','Yuborish'))))+
    v.dialog('out'+idx,t('Подтвердить выезд?','Chiqishni tasdiqlaysizmi?')+suffix,form('checkout',
      hidden('confirm','yes')+hidden('lastOrder',current[0]?.id??0)+hidden('rejected',current.filter(o=>o.status==='rejected').length)+
      '<h3>'+esc(room.guest)+'</h3>'+(waiting.length?'<div class="bad" role="alert"><b>'+t('Есть недоставленный заказ','Yetkazilmagan buyurtma bor')+'</b><br>'+
        waiting.map(o=>'№ '+o.id+' · '+orderStatus(t,o)).join('<br>')+'</div>':'')+bill(v,current,currency)+
      `<p>${t('Все телевизоры номера получат команду очистки при следующем подключении.','Xonadagi barcha televizorlar keyingi ulanishda tozalash buyrug‘ini oladi.')}</p>
      <div class="actions"><button type="button" data-close>${t('Отмена','Bekor qilish')}</button>${v.submit(t('Подтвердить выезд','Chiqishni tasdiqlash'),'danger')}</div>`))
}

function answers(v:View,o:Order) {
  const t=v.t, button=(action:string,label:string,attrs='')=>`<button name="action" value="${action}" ${attrs}>${label}</button>`
  const body=o.status==='new' ? minutes.map(m=>button(m,m==='60'?t('60 мин','60 daqiqa'):m)).join('')+
      button('rejected',t('Отклонить','Rad etish'),`class="danger" data-confirm="${t('Отклонить заказ?','Buyurtma rad etilsinmi?')}"`) :
    o.status==='cooking' ? button('done',t('Доставлено','Yetkazildi')) : ''
  return body && v.form('order',hidden('id',o.id)+body,'answers')
}

function orders(v:View,list:Order[],room:Room,now:number) {
  const t=v.t
  if (!list.length) return '<div class="no-orders">'+icon('tray')+t('Заказов нет','Buyurtmalar yo‘q')+'</div>'
  // Open while an order waits for an answer, so that its buttons are in sight.
  return `<details class="orders" ${list.some(o=>o.status==='new' && o.stayId===room.stayId)?'open':''}><summary>${icon('tray')}${t('Заказы','Buyurtmalar')} · ${list.length} ${icon('down')}</summary>
    ${list.map(o=>`<div class="order"><b>№ ${o.id} · ${new Date(o.created).toLocaleString(v.uz?'uz-UZ':'ru-RU')}</b>
      ${o.stayId!==room.stayId?'<small>'+t('Предыдущее проживание','Oldingi turar joy')+'</small>':''}
      ${(JSON.parse(o.lines) as Line[]).map(l=>`<div>${esc(l.name)} × ${l.quantity}</div>`).join('')}
      <b>${money(o.total,o.currency)}</b>
      <span class="${unanswered(o,now)||o.status==='rejected'?'bad':o.status==='done'?'good':'warn'}">${t('Статус','Holati')}: ${orderStatus(t,o)}</span>
      ${o.stayId===room.stayId?answers(v,o):''}
      <small>${o.delivery==='pending'?t('Ожидает отправки в Telegram','Telegramga yuborish kutilmoqda'):
        o.delivery==='sent'?t('Отправлено в Telegram','Telegramga yuborildi'):t('Без Telegram · консоль','Telegram yo‘q · konsol')}</small></div>`).join('')}</details>`
}

export function dashboard(s: Store,v:View) {
  const t=v.t, now=s.now()
  const rooms=s.all<Room>('SELECT * FROM rooms ORDER BY length(number),number')
  const devices=s.all<Device>('SELECT * FROM devices ORDER BY id')
  const list=s.all<Order>(`SELECT o.* FROM orders o JOIN rooms r ON o.room=r.number
    WHERE o.stayId=r.stayId OR delivery='pending' ORDER BY o.id DESC`)
  const currency=s.config().currency
  const late=list.filter(o=>unanswered(o,now) && rooms.some(r=>r.stayId===o.stayId))
  const cards=rooms.map((room,i)=>{
    const tvs=devices.filter(d=>d.room===room.number)
    const n=tvs.filter(d=>now-d.lastSeen<=120000).length
    const online=!tvs.length?t('Нет ТВ','TV yo‘q'):n===0?t('Офлайн','Oflayn'):n===tvs.length?t('Онлайн','Onlayn'):`${n}/${tvs.length} ${t('онлайн','onlayn')}`
    const [cls,label]=status(v,tvs)
    const occupied=Boolean(room.guest)
    const alarms=[...new Set(tvs.map(d=>d.alarm).filter(Boolean))]
    const roomOrders=list.filter(o=>o.room===room.number)
    const message=icon('message')+'<span class="msglabel">'+t('Сообщение','Xabar')+'</span>'
    const flags=[occupied?'busy':'free',tvs.length && tvs.length>n?'offline':'',cls==='warn'||cls==='bad'?'issue':'']
    return `<article class="room ${late.some(o=>o.room===room.number)?'alarm':''}" id="room-${esc(room.number)}" data-terms="${esc(room.number+' '+room.guest)}" data-flags="${flags.join(' ')}">
      <header><h2><span>№</span> ${esc(room.number)}</h2><span class="pill ${n===0?'muted':n===tvs.length?'good':'warn'}"><i></i>${online}</span></header>
      <section class="guest">
      ${occupied?`<div class="guestname"><strong>${esc(room.guest)}</strong><small>${esc(room.language.toUpperCase())}</small>
        ${open('edit'+i,icon('edit')+'<span class="sr">'+t('Изменить','Tahrirlash')+'</span>','bare')}</div>
        <div class="meta">${departure(v,room,now)}${alarms.length?icon('bell')+alarms.join(', '):''}</div>`:
        `<strong class="vacant">${t('Свободен','Bo‘sh')}</strong><div class="meta">${icon('door')}${t('Нет гостя','Mehmon yo‘q')}</div>`}
      </section>
      <details class="devices" ${tvs.length?'':'inert'}><summary>
        <span class="${cls}">${icon(cls==='good'?'check':cls==='muted'?'tv':cls==='warn'?'clock':'warn')}${label}</span>
        ${tvs.length?'<span>'+icon('tv')+tvs.length+icon('down')+'</span>':''}</summary>
        ${tvs.map(d=>deviceDetails(v,d,now)).join('')}</details>
      ${orders(v,roomOrders,room,now)}
      <footer>${occupied?open('msg'+i,message,'msg'):'<button class="msg" disabled>'+message+'</button>'}
      ${occupied?open('out'+i,t('Выезд','Chiqish'),'out'):open('checkin'+i,t('Заезд','Kirish'),'primary grow')}</footer>
      ${guestForms(v,room,i,roomOrders,now,currency)}</article>`
  })
  const filters = [['all',t('Все','Barchasi')],['busy',t('Заняты','Band')],['free',t('Свободны','Bo‘sh')],
    ['offline',t('Офлайн','Oflayn')],['issue',t('Очистка','Tozalash')]]
  return `<div class="heading"><h1>${t('Телевизоры','Televizorlar')}</h1>
    ${v.user?.role==='admin'?'<a class="button primary" href="/hotel#pair">'+icon('plus')+t('Привязать ТВ','TV ulash')+'</a>':''}</div>
    <div id="late" role="alert">${late.map(o=>`<a href="#room-${encodeURIComponent(o.room)}">${icon('warn')}<span>${t('Номер','Xona')} ${esc(o.room)}:
      ${t('кухня не ответила на заказ № '+o.id,'oshxona № '+o.id+' buyurtmaga javob bermadi')} · ${Math.floor((now-o.created)/60000)} ${t('мин','daqiqa')}</span></a>`).join('')}</div>
    <p class="warn" id="mute" hidden>${t('Звук выключен браузером. Нажмите в любом месте страницы.','Brauzer ovozni o‘chirgan. Sahifaning istalgan joyini bosing.')}</p>
    <div class="filters"><div>${filters.map(([id,name])=>`<button data-filter="${id}" aria-pressed="${id==='all'}">${name} <small></small></button>`).join('')}</div>
    <label class="search">${icon('search')}<input type="search" placeholder="${t('Номер или гость','Xona yoki mehmon')}" aria-label="${t('Поиск','Qidiruv')}"></label></div>
    <div class="grid" id="rooms">${cards.join('')}</div>
    <p id="empty" hidden>${rooms.length?t('Совпадений нет','Natija topilmadi'):t('Добавьте номер на странице «Гостиница».','«Mehmonxona» sahifasida xona qo‘shing.')}</p>
    <p class="hint" id="live">${icon('clock')}${t('Обновление каждые 30 секунд','Har 30 soniyada yangilanadi')}</p>
    <p class="warn" id="stale" hidden>${t('Нет связи с сервером. Показаны последние данные.','Server bilan aloqa yo‘q. Oxirgi ma’lumotlar ko‘rsatilgan.')}</p>`
}
