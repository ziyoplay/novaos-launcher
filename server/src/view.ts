import type {Order,User} from './core.ts'

export const esc = (value: unknown) => String(value??'').replaceAll('&','&amp;').replaceAll('<','&lt;')
  .replaceAll('>','&gt;').replaceAll('"','&quot;').replaceAll("'",'&#39;')
const paths = {
  tv:'M4 4h16q2 0 2 2v10q0 2-2 2H4q-2 0-2-2V6q0-2 2-2M8 21h8m-4-3v3',
  food:'M3 3v6q0 3 3 3t3-3V3M6 3v18M19 21V3q-5 2-5 10h5',
  hotel:'M3 21h18M5 21V4a1 1 0 011-1h12a1 1 0 011 1v17M9 7h1m4 0h1M9 11h1m4 0h1m-5 10v-6h4v6',
  user:'M4 21v-2a5 5 0 015-5h6a5 5 0 015 5v2M16 7a4 4 0 11-8 0 4 4 0 018 0',
  exit:'M10 4H5q-2 0-2 2v12q0 2 2 2h5m-1-8h12m-5-5 5 5-5 5',
  plus:'M12 5v14M5 12h14',down:'M6 9l6 6 6-6',close:'M6 6l12 12M6 18 18 6',
  message:'M5 4h14a2 2 0 012 2v10a2 2 0 01-2 2H9l-6 4V6a2 2 0 012-2M7 9h10m-10 4h6',
  clock:'M21 12a9 9 0 11-18 0 9 9 0 0118 0M12 7v5l3 2',
  bell:'M4 17h16l-2-3V9a6 6 0 00-12 0v5l-2 3m6 3q2 2 4 0M12 3V2',
  check:'M9 12l2 2 4-4M21 12a9 9 0 11-18 0 9 9 0 0118 0',
  warn:'M11 4q1-2 2 0l9 15q1 2-2 2H4q-3 0-2-2ZM12 10v4m0 3v.1',
  search:'M17 10a7 7 0 11-14 0 7 7 0 0114 0m-2 5 6 6',
  edit:'m4 16-1 5 5-1L21 7l-4-4ZM14 6l4 4',
  key:'M14 11a6 6 0 10-2-2l-9 9v3h4v-3h3v-3ZM17 7h.1',
  globe:'M22 12a10 10 0 11-20 0 10 10 0 0120 0M2 12h20M12 2q-9 10 0 20 9-10 0-20',
  door:'M3 21h18M6 21V4h12v17M14 12v1',
  arrow:'M4 12h15m-6-6 6 6-6 6',back:'M19 12H5m6-6-6 6 6 6',
  send:'M3 11 21 3l-7 18-3-8-8-2m8 2L21 3',
  eye:'M2 12q10-15 20 0-10 15-20 0M15 12a3 3 0 11-6 0 3 3 0 016 0',
  calendar:'M4 5h16v16H4zM4 10h16M8 3v4m8-4v4',
  tray:'M2 18h20M4 15a8 8 0 0116 0ZM12 7V4m-2 0h4'
}
export function icon(name: keyof typeof paths) {
  return `<svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${paths[name]}"/></svg>`
}
export const brand = '<span class="brand"><i></i>NovaOS</span>'
export const hidden = (name:string,value:unknown)=>`<input type="hidden" name="${name}" value="${esc(value)}">`
export const input = (label:string,name:string,value:unknown='',type='text',attrs='required maxlength="120"')=>
  `<label>${label}<input name="${name}" type="${type}" value="${esc(value)}" ${attrs}></label>`
export const area = (label:string,name:string,value:unknown='',attrs='required maxlength="1000"')=>
  `<label>${label}<textarea name="${name}" rows="3" ${attrs}>${esc(value)}</textarea></label>`
export function select(label:string,name:string,items:Record<string,string>,current:string) {
  return `<label>${label}<select name="${name}" required>${Object.entries(items).map(([key,val])=>
    `<option value="${esc(key)}" ${key===current?'selected':''}>${esc(val)}</option>`).join('')}</select></label>`
}
export const open = (id:string,text:string,cls='')=>`<button type="button" class="${cls}" data-open="${id}">${text}</button>`
export const money = (n:number,unit:string)=>n.toLocaleString('ru-RU')+' '+esc(unit)
export const locale = (uz:boolean)=>(ru:string,other:string)=>uz?other:ru
export function orderStatus(t:ReturnType<typeof locale>,o:Order) {
  if (o.status==='new') return t('ждёт ответа кухни','oshxona javobi kutilmoqda')
  if (o.status==='rejected') return t('отклонён','rad etildi')
  if (o.status==='done') return t('доставлен','yetkazildi')
  const time=new Date(o.due!).toLocaleTimeString('ru-RU',{hour:'2-digit',minute:'2-digit'})
  return t('готовим, примерно к '+time,'tayyorlanmoqda, taxminan '+time+' gacha')
}

export function doc(uz:boolean,title:string,body:string) {
  return `<!doctype html><html lang="${uz?'uz':'ru'}"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
    <title>${esc(title)} · NovaOS</title><link rel="icon" href="/mark.svg"><link rel="stylesheet" href="/style.css">
    <script defer src="/ui.js"></script></head><body>${body}</body></html>`
}

export class View {
  uz:boolean
  t:ReturnType<typeof locale>
  csrf:string
  user?:User
  constructor(uz:boolean,csrf:string,user?:User) {
    this.uz=uz
    this.t=locale(uz)
    this.csrf=csrf
    this.user=user
  }
  form(path:string,body:string,cls='',files=false) {
    return `<form action="/${path}" method="post" class="${cls}" ${files?'enctype="multipart/form-data"':''}>${hidden('_csrf',this.csrf)}${body}</form>`
  }
  dialog(id:string,title:string,body:string) {
    return `<dialog id="${id}" aria-labelledby="title-${id}"><header><h2 id="title-${id}">${title}</h2>
      <button type="button" class="bare" data-close aria-label="${this.t('Закрыть','Yopish')}">${icon('close')}</button></header>${body}</dialog>`
  }
  lang(path:string) {
    return this.form('language',hidden('to',path)+`<button class="bare language" title="${this.uz?'Русский':'O‘zbekcha'}">${icon('globe')}${this.uz?'RU':'UZ'}</button>`)
  }
  submit(label=this.t('Сохранить','Saqlash'),cls='primary') {
    return `<button class="${cls}">${label}</button>`
  }
  remove() {
    return `<button name="remove" value="1" formnovalidate class="danger" data-confirm="${this.t('Удалить запись?','Yozuv o‘chirilsinmi?')}">${this.t('Удалить','O‘chirish')}</button>`
  }
  page(path:string,hotel:string,body:string,ok:string,demo:boolean) {
    const t=this.t, admin=this.user?.role==='admin'
    const tabs=[['/',t('Телевизоры','Televizorlar'),icon('tv')],['/menu',t('Меню','Menyu'),icon('food')],['/hotel',t('Гостиница','Mehmonxona'),icon('hotel')]]
    const notices:Record<string,string> = {save:t('Сохранено','Saqlandi'),message:t('Сообщение сохранено для ТВ','Xabar TV uchun saqlandi'),
      checkout:t('Выезд оформлен','Chiqish qayd etildi'),checkin:t('Заезд оформлен','Kirish qayd etildi'),
      edit:t('Данные гостя обновлены','Mehmon ma’lumotlari yangilandi'),pair:t('Код принят. Ожидаем подключения ТВ','Kod qabul qilindi. TV ulanishi kutilmoqda'),
      unlink:t('Телевизор отвязан','TV uzildi'),order:t('Статус заказа изменён','Buyurtma holati o‘zgardi')}
    return doc(this.uz,tabs.find(row=>row[0]===path)![1],`
      <header class="bar"><div class="wrap">${brand}
      <nav>${tabs.slice(0,admin?3:1).map(([url,name,svg])=>`<a ${url===path?'aria-current="page"':''} href="${url}">${svg}${name}</a>`).join('')}</nav>
      <div class="tools">${this.lang(path)}<span class="avatar">${esc(this.user!.login[0].toUpperCase())}</span>
        <div class="account"><b>${esc(this.user!.login)}</b><small>${admin?t('Администратор','Administrator'):t('Ресепшн','Resepshn')}</small></div>
        ${this.form('logout',`<button class="bare" title="${t('Выйти','Chiqish')}">${icon('exit')}</button>`)}</div></div></header>
      <main class="wrap"><div class="property">${icon('hotel')}${esc(hotel)}${demo?'<span class="pill blue">'+t('Демо','Demo')+'</span>':''}</div>
      ${body}</main>${Object.hasOwn(notices,ok)?'<div class="toast" role="status">'+icon('check')+notices[ok]+'</div>':''}`)
  }
  login(hotel:string,demo:boolean,error=false) {
    const t=this.t
    return doc(this.uz,t('Вход','Kirish'),`<main class="login">
      <section class="scene"><div>${brand}</div><div class="hotel-name">${esc(hotel)}</div></section>
      <section class="signin"><header>${brand}${this.lang('/login')}</header>
      ${this.form('login',`<div><div class="property">${icon('hotel')}${esc(hotel)}${demo?'<span class="pill blue">'+t('Демо','Demo')+'</span>':''}</div>
      <h1>${t('Вход в панель','Panelga kirish')}</h1><p>${t('Для сотрудников гостиницы','Mehmonxona xodimlari uchun')}</p></div>
      ${error?'<div class="bad" role="alert">'+t('Неверный логин или пароль','Login yoki parol noto‘g‘ri')+'</div>':''}
      ${input(t('Логин','Login'),'login','','text','required autocomplete="username" autocapitalize="none" maxlength="48"')}
      <div class="password">${input(t('Пароль','Parol'),'password','','password','required autocomplete="current-password" maxlength="256"')}
      <button type="button" data-eye class="bare" aria-label="${t('Показать пароль','Parolni ko‘rsatish')}">${icon('eye')}</button></div>
      ${this.submit(t('Войти','Kirish')+icon('arrow'))}`, 'stack')}</section></main>`)
  }
}
