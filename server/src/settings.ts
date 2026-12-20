import {icon, esc, open, money, input, area, hidden, select, type View} from './view.ts'
import type {Store} from './db.ts'
import type {Room,Device,Category,Dish,Entry,User} from './core.ts'
import {deviceDetails} from './dashboard.ts'

function photo(v:View,label:string,name:string,url='') {
  return `<div class="photo">${url?'<img alt="" src="'+esc(url)+'">':''}
    <div>${input(label,name,'','file','accept="image/png,image/jpeg"')}
    ${url?'<label class="check"><input type="checkbox" name="remove_'+name+'">'+v.t('Убрать фото','Rasmni olib tashlash')+'</label>':''}
    <small>PNG / JPEG · ${v.t('до 5 МБ','5 MB gacha')}</small></div></div>`
}
const end=(v:View,id:unknown)=>'<div class="actions">'+(id?v.remove():'')+v.submit()+'</div>'

export function menu(s:Store,v:View) {
  const t=v.t,unit=s.config().currency
  const cats=s.all<Category>('SELECT * FROM categories ORDER BY id')
  const dishes=s.all<Dish>('SELECT * FROM dishes ORDER BY id')
  const fallback='<small>'+t('Пустой перевод: гость увидит русский текст.','Tarjima bo‘sh bo‘lsa, mehmon ruscha matnni ko‘radi.')+'</small>'
  function category(c?:Category) {
    return v.dialog('cat'+(c?.id??''),t('Категория','Turkum'),v.form('category',
      hidden('id',c?.id)+input(t('Название','Nomi')+' · RU','name',c?.name)+
      input(t('Название','Nomi')+' · UZ','nameUz',c?.nameUz,'text','maxlength="120"')+
      input(t('Название','Nomi')+' · EN','nameEn',c?.nameEn,'text','maxlength="120"')+fallback+end(v,c),'stack'))
  }
  function dish(d?:Dish) {
    return v.dialog('dish'+(d?.id??''),d?t('Изменить блюдо','Taomni tahrirlash'):t('Добавить блюдо','Taom qo‘shish'),v.form('dish',
      hidden('id',d?.id)+select(t('Категория','Turkum'),'category',Object.fromEntries(cats.map(c=>[c.id,c.name])),String(d?.category))+
      input(t('Название','Nomi')+' · RU','name',d?.name,'text','required maxlength="100"')+
      input(t('Название','Nomi')+' · UZ','nameUz',d?.nameUz,'text','maxlength="100"')+
      input(t('Название','Nomi')+' · EN','nameEn',d?.nameEn,'text','maxlength="100"')+
      area(t('Описание','Tavsif')+' · RU','description',d?.description,'maxlength="500"')+
      area(t('Описание','Tavsif')+' · UZ','descriptionUz',d?.descriptionUz,'maxlength="500"')+
      area(t('Описание','Tavsif')+' · EN','descriptionEn',d?.descriptionEn,'maxlength="500"')+fallback+
      input(t('Цена','Narx')+' · '+esc(unit),'price',d?.price,'number','min="0" max="1000000000" required')+
      photo(v,t('Фото','Rasm'),'image',d?.image)+
      `<label class="check"><input type="checkbox" name="unavailable" ${d?.available===0?'checked':''}>${t('Нет в наличии','Mavjud emas')}</label>`+end(v,d),'stack',true))
  }
  return `<div class="heading"><h1>${t('Меню','Menyu')}</h1><div class="actions">
    ${open('cat',icon('plus')+t('Категория','Turkum'))}
    ${cats.length?open('dish',icon('plus')+t('Добавить блюдо','Taom qo‘shish'),'primary'):''}</div></div>
    ${category()}${dish()}
    ${cats.map(c=>`<section class="box"><header><h2>${esc(c.name)}</h2>
      ${open('cat'+c.id,icon('edit')+t('Изменить','Tahrirlash'),'bare')}${category(c)}</header>
      ${dishes.filter(d=>d.category===c.id).map(d=>`
       <div class="line dish">
       ${d.image?'<img alt="" src="'+esc(d.image)+'">':'<div class="placeholder">'+icon('tray')+'</div>'}
       <div class="grow"><b>${esc(d.name)}</b><small>${esc(d.description)}</small></div>
       <b>${money(d.price,unit)}</b>
       ${v.form('dish',hidden('id',d.id)+hidden('toggle','1')+`<button class="stock ${d.available?'good':'warn'}" title="${t('Изменить наличие','Mavjudlikni o‘zgartirish')}">${d.available?t('В наличии','Mavjud'):t('Нет в наличии','Mavjud emas')}</button>`)}
       ${open('dish'+d.id,icon('edit')+'<span class="sr">'+t('Изменить','Tahrirlash')+'</span>','bare')}${dish(d)}</div>`).join('')}
    </section>`).join('')||'<p>'+t('Создайте первую категорию.','Birinchi turkumni yarating.')+'</p>'}`
}

function section(v:View,key:'spa'|'city'|'today',title:string,items:Entry[],currency:string) {
  const t=v.t
  function editor(item?:Entry) {
    let fields=hidden('id',item?.id)+hidden('section',key)+input(t('Название','Nomi'),'title',item?.title)
    if(key==='spa') fields+=input(t('Часы работы','Ish vaqti'),'hours',item?.hours)+
      input(t('Цена','Narx')+' · '+esc(currency),'price',item?.price,'number','required min="0" max="1000000000"')+photo(v,t('Фото','Rasm'),'image',item?.image)
    if(key==='today') fields+=input(t('Время','Vaqt'),'time',item?.time)+input(t('Место','Joy'),'place',item?.place)
    if(key==='city') fields+=area(t('Описание','Tavsif'),'description',item?.description)+
      input(t('Расстояние','Masofa'),'distance',item?.distance)+input(t('Ссылка на карту','Xarita havolasi'),'mapUrl',item?.mapUrl,'url','required maxlength="2048"')
    return v.dialog(key+(item?.id??'new'),title,v.form('content',fields+end(v,item),'stack',key==='spa'))
  }
  return `<section class="box" id="${key}"><header><h2>${title}</h2>${open(key+'new',icon('plus')+t('Добавить','Qo‘shish'))}</header>
    ${editor()}${items.map(x=>`<div class="line">${x.image?'<img alt="" src="'+esc(x.image)+'">':''}
      <div class="grow"><b>${esc(x.title)}</b><small>${esc(x.time||x.hours||x.distance)}
      · ${key==='spa'?money(x.price!,currency):esc(x.place||x.description)}</small></div>
      ${open(key+x.id,icon('edit')+t('Изменить','Tahrirlash'),'bare')}${editor(x)}</div>`).join('')}</section>`
}

function staff(s:Store,v:View) {
  const t=v.t,roles={admin:t('Администратор','Administrator'),reception:t('Ресепшн','Resepshn')}
  function editor(u?:User) {
    const self=u && u.id===v.user!.id
    return v.dialog('user'+(u?.id??''),t('Сотрудник','Xodim'),v.form('staff',hidden('id',u?.id)+
      input(t('Логин','Login'),'login',u?.login,'text','required maxlength="48" pattern="[a-zA-Z0-9._\\-]+"')+
      select(t('Роль','Rol'),'role',self?{admin:roles.admin}:roles,u?.role??'reception')+
      input((u?t('Новый пароль, если нужно','Zarur bo‘lsa yangi parol'):t('Пароль','Parol'))+' · 12+','password','','password',
        'minlength="12" maxlength="256" autocomplete="new-password" '+(u?'':'required'))+
      (self?'<small>'+t('После сохранения войдите снова.','Saqlagandan keyin qayta kiring.')+'</small>':'')+end(v,!self&&u),'stack'))
  }
  return `<section class="box" id="staff"><header><h2>${t('Сотрудники','Xodimlar')}</h2>${open('user',icon('plus')+t('Добавить','Qo‘shish'))}</header>
    ${editor()}${s.all<User>('SELECT id,login,role FROM users ORDER BY login').map(u=>`
      <div class="line"><div class="grow"><b>${esc(u.login)}</b><small>${roles[u.role]}</small></div>${open('user'+u.id,icon('edit')+t('Изменить','Tahrirlash'),'bare')}${editor(u)}</div>`).join('')}</section>`
}
function pairing(s:Store,v:View) {
  const t=v.t
  const rooms=s.all<Room>('SELECT * FROM rooms ORDER BY length(number),number')
  const devices=s.all<Device>('SELECT * FROM devices ORDER BY id')
  const waiting=s.all<{room:string}>('SELECT room FROM pairs WHERE expires>? AND room IS NOT NULL',s.now())
  function title(n:string) {
    return '№ '+n+' · '+(devices.filter(d=>d.room===n).length+waiting.filter(p=>p.room===n).length)+'/2'
  }
  return `<section class="box" id="pair"><header><h2>${t('Привязка ТВ','TV ulash')}</h2>${open('newroom',icon('plus')+t('Номер','Xona'))}</header>
    ${v.dialog('newroom',t('Добавить номер','Xona qo‘shish'),v.form('rooms',input(t('Номер','Xona'),'number','','text','required maxlength="20"')+v.submit(),'stack'))}
    ${rooms.length?v.form('bind',select(t('Номер','Xona'),'room',Object.fromEntries(rooms.map(r=>[r.number,title(r.number)])),'')+
      input(t('Код с экрана ТВ','TV ekranidagi kod'),'code','','text','inputmode="numeric" maxlength="6" pattern="[0-9]{6}" placeholder="000000" required')+
      v.submit(t('Привязать','Ulash')),'inline'):''}
    <p>${t('Код действует 10 минут. К номеру можно привязать два ТВ.','Kod 10 daqiqa amal qiladi. Xonaga ikkita TV ulash mumkin.')}</p>
    ${waiting.map(p=>'<p class="warn">№ '+esc(p.room)+' · '+t('Ожидание ТВ','TV kutilmoqda')+'</p>').join('')}
    ${rooms.map(r=>`<details class="bound"><summary>${esc(title(r.number))}${icon('down')}</summary>
      ${devices.filter(d=>d.room===r.number).map(d=>deviceDetails(v,d,s.now(),true)).join('')||'<p>'+t('Нет телевизоров','Televizor yo‘q')+'</p>'}</details>`).join('')}</section>`
}

export function hotel(s:Store,v:View) {
  const h=s.config(),t=v.t
  const labels={general:t('Основное','Asosiy'),pair:t('Привязка ТВ','TV ulash'),today:t('Сегодня в отеле','Bugun mehmonxonada'),
    spa:t('Спа и услуги','Spa va xizmatlar'),city:t('Город','Shahar'),staff:t('Сотрудники','Xodimlar')}
  return `<div class="heading"><h1>${t('Гостиница','Mehmonxona')}</h1></div>
  <div class="settings"><aside>${Object.entries(labels).map(([id,label])=>'<a href="#'+id+'">'+label+'</a>').join('')}</aside>
  <div><section class="box" id="general"><header><h2>${labels.general}</h2></header>
    ${v.form('hotel',
    input(t('Название гостиницы','Mehmonxona nomi'),'hotelName',h.hotelName)+input(t('Телефон ресепшн','Resepshn raqami'),'receptionPhone',h.receptionPhone)+
    photo(v,t('Логотип','Logotip'),'logo',h.logo)+photo(v,t('Фон','Fon'),'background',h.background)+
    '<h3>Wi-Fi</h3>'+input(t('Сеть','Tarmoq'),'ssid',h.wifi.ssid,'text','maxlength="64"')+
    select(t('Защита','Himoya'),'security',{WPA:'WPA / WPA2',WEP:'WEP',nopass:t('Открытая сеть','Ochiq tarmoq')},h.wifi.security)+
    input(t('Пароль Wi-Fi','Wi-Fi paroli'),'wifiPassword',h.wifi.password,'text','maxlength="128"')+
    input(t('Валюта меню','Menyu valyutasi'),'currency',h.currency,'text','required maxlength="10"')+
    '<h3>'+t('Кухня','Oshxona')+'</h3>'+input(t('Заказы с','Buyurtmalar boshlanishi'),'kitchenFrom',h.kitchenFrom,'time')+
    input(t('Заказы до','Buyurtmalar tugashi'),'kitchenTo',h.kitchenTo,'time')+
    '<small class="span">'+t('Одинаковое время: круглосуточно.','Vaqt bir xil bo‘lsa: kechayu kunduz.')+'</small>'+
    '<h3>'+t('Погода и ТВ','Ob-havo va TV')+'</h3>'+input(labels.city,'city',h.weather.city)+
    input(t('Заставка через, мин','Ekran saqlagich, daqiqa'),'screensaverMinutes',h.screensaverMinutes,'number','min="1" max="1440" required')+
    input(t('Широта','Kenglik'),'latitude',h.weather.latitude,'number','step="any" min="-90" max="90" required')+
    input(t('Долгота','Uzunlik'),'longitude',h.weather.longitude,'number','step="any" min="-180" max="180" required')+
    input(t('Ночь с','Tun boshlanishi'),'nightFrom',h.nightFrom,'time')+input(t('Ночь до','Tun tugashi'),'nightTo',h.nightTo,'time')+
    input(t('Плейлист M3U','M3U pleylisti'),'playlistUrl',h.playlistUrl,'url','maxlength="2048" placeholder="https://"')+
    input(t('Телепрограмма XMLTV','XMLTV dasturi'),'epgUrl',h.epgUrl,'url','maxlength="2048" placeholder="https://"')+
    '<div class="span">'+area(t('Не удалять аккаунты · по одному в строке','Hisoblarni o‘chirmaslik · har qatorga bittadan'),'keepAccounts',h.keepAccounts.join('\n'),'maxlength="4000"')+'</div>'+
    '<div class="span">'+v.submit()+'</div>','columns',true)}
  </section>${pairing(s,v)}
  ${section(v,'today',labels.today,h.today,h.currency)}${section(v,'spa',labels.spa,h.spa,h.currency)}
  ${section(v,'city',labels.city,h.city,h.currency)}${staff(s,v)}</div></div>`
}
