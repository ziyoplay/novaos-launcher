import { DatabaseSync, backup, type SQLInputValue } from 'node:sqlite'
import { existsSync, mkdirSync } from 'node:fs'
import { rename } from 'node:fs/promises'
import { setTimeout as sleep } from 'node:timers/promises'
import { join } from 'node:path'
import { randomUUID } from 'node:crypto'
import { hotelDay, passwordHash, type Hotel, type Options } from './core.ts'

const schema = `
CREATE TABLE IF NOT EXISTS hotel (id INTEGER PRIMARY KEY CHECK(id=1), config TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS users (id INTEGER PRIMARY KEY, login TEXT UNIQUE COLLATE NOCASE, hash TEXT NOT NULL,
  role TEXT CHECK(role IN ('admin','reception')));
CREATE TABLE IF NOT EXISTS sessions (hash TEXT PRIMARY KEY, user INTEGER REFERENCES users ON DELETE CASCADE, expires INTEGER);
CREATE TABLE IF NOT EXISTS rooms (number TEXT PRIMARY KEY, stayId TEXT UNIQUE NOT NULL, guest TEXT DEFAULT '',
  language TEXT DEFAULT 'ru', checkout TEXT DEFAULT '', checkoutDate TEXT NOT NULL DEFAULT '', version INTEGER NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS devices (id INTEGER PRIMARY KEY AUTOINCREMENT, room TEXT REFERENCES rooms, hash TEXT UNIQUE,
  model TEXT DEFAULT '', sdk INTEGER, android TEXT DEFAULT '', owner INTEGER, lastSeen INTEGER DEFAULT 0,
  status TEXT DEFAULT 'pending', failed TEXT DEFAULT '[]', account TEXT DEFAULT '', alarm TEXT DEFAULT '',
  readThrough INTEGER DEFAULT 0, demo INTEGER DEFAULT 0);
CREATE TABLE IF NOT EXISTS pairs (code TEXT PRIMARY KEY, secret TEXT UNIQUE, expires INTEGER, room TEXT REFERENCES rooms);
CREATE TABLE IF NOT EXISTS messages (id INTEGER PRIMARY KEY AUTOINCREMENT, room TEXT REFERENCES rooms,
  stayId TEXT, text TEXT, created INTEGER);
CREATE TABLE IF NOT EXISTS categories (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT UNIQUE);
CREATE TABLE IF NOT EXISTS dishes (id INTEGER PRIMARY KEY AUTOINCREMENT, category INTEGER NOT NULL REFERENCES categories,
  name TEXT, description TEXT, price INTEGER NOT NULL, available INTEGER, image TEXT DEFAULT '');
CREATE TABLE IF NOT EXISTS orders (id INTEGER PRIMARY KEY AUTOINCREMENT, room TEXT REFERENCES rooms, stayId TEXT NOT NULL,
  clientId TEXT NOT NULL, lines TEXT NOT NULL, total INTEGER NOT NULL, currency TEXT, created INTEGER,
  delivery TEXT DEFAULT 'pending', attempts INTEGER DEFAULT 0, nextTry INTEGER DEFAULT 0, UNIQUE(room,stayId,clientId));
CREATE INDEX IF NOT EXISTS queue ON orders(delivery,nextTry);
`
// Orders the kitchen received before statuses existed are long served, so they must not ask for an answer now.
const orderStatuses = `
ALTER TABLE categories ADD COLUMN nameUz TEXT NOT NULL DEFAULT '';
ALTER TABLE categories ADD COLUMN nameEn TEXT NOT NULL DEFAULT '';
ALTER TABLE dishes ADD COLUMN nameUz TEXT NOT NULL DEFAULT '';
ALTER TABLE dishes ADD COLUMN nameEn TEXT NOT NULL DEFAULT '';
ALTER TABLE dishes ADD COLUMN descriptionUz TEXT NOT NULL DEFAULT '';
ALTER TABLE dishes ADD COLUMN descriptionEn TEXT NOT NULL DEFAULT '';
ALTER TABLE orders ADD COLUMN status TEXT NOT NULL DEFAULT 'new' CHECK(status IN ('new','cooking','done','rejected'));
ALTER TABLE orders ADD COLUMN due INTEGER;
ALTER TABLE orders ADD COLUMN changed INTEGER NOT NULL DEFAULT 0;
ALTER TABLE orders ADD COLUMN message INTEGER;
ALTER TABLE orders ADD COLUMN shown TEXT NOT NULL DEFAULT 'new';
UPDATE orders SET status='done' WHERE delivery<>'pending';
`

export class Store {
  db: DatabaseSync
  dir: string
  now: () => number
  constructor(opts: Options) {
    this.dir = opts.dir
    this.now = opts.now ?? Date.now
    for (const d of ['uploads','backups']) mkdirSync(join(this.dir,d), {recursive:true})
    this.db = new DatabaseSync(join(this.dir, 'novaos.sqlite'))
    this.db.exec('PRAGMA journal_mode=WAL; PRAGMA foreign_keys=ON; PRAGMA busy_timeout=5000;')
    this.db.exec(schema)
    if (!this.one("SELECT 1 FROM pragma_table_info('rooms') WHERE name='checkoutDate'")) {
      this.transaction(()=>{
        this.db.exec("ALTER TABLE rooms ADD COLUMN checkoutDate TEXT NOT NULL DEFAULT ''")
        // Only the untouched sample stays have known demo dates. Staff must date older real stays.
        if (opts.demo) demoDates(this)
      })
    }
    if (!this.one("SELECT 1 FROM pragma_table_info('orders') WHERE name='status'"))
      this.transaction(()=>this.db.exec(orderStatuses))
  }
  one<T>(sql: string, ...params: SQLInputValue[]) {
    return this.db.prepare(sql).get(...params) as T | undefined
  }
  all<T>(sql: string, ...params: SQLInputValue[]) {
    return this.db.prepare(sql).all(...params) as T[]
  }
  run(sql: string, ...params: SQLInputValue[]) {
    return this.db.prepare(sql).run(...params)
  }
  transaction<T>(op: () => T) {
    this.db.exec('BEGIN IMMEDIATE')
    try {
      const result = op()
      this.db.exec('COMMIT')
      return result
    } catch (err) {
      this.db.exec('ROLLBACK')
      throw err
    }
  }
  config(): Hotel {
    // A hotel saved before kitchen hours existed keeps taking orders round the clock.
    return {kitchenFrom:'00:00',kitchenTo:'00:00',...JSON.parse(this.one<{config:string}>('SELECT config FROM hotel')!.config)}
  }
  save(config: Hotel) {
    this.run('INSERT OR REPLACE INTO hotel VALUES (1,?)', JSON.stringify(config))
  }
  async dailyBackup() {
    const d = new Date(this.now())
    const day = [d.getFullYear(), String(d.getMonth()+1).padStart(2,'0'), String(d.getDate()).padStart(2,'0')].join('-')
    const file = join(this.dir, 'backups', day + '.sqlite')
    if (existsSync(file)) return
    await backup(this.db, file + '.tmp')
    // Windows may briefly retain the file handle after sqlite3_backup_finish.
    for (let attempt=0;;attempt++) {
      try {
        await rename(file + '.tmp', file)
        break
      } catch (err) {
        if ((err as NodeJS.ErrnoException).code !== 'EPERM' || attempt >= 5) throw err
        await sleep(100)
      }
    }
  }
  async init(opts: Options) {
    if (this.one('SELECT id FROM hotel')) return
    if (!opts.adminPassword || opts.adminPassword.length < 12) throw Error('Set ADMIN_PASSWORD (12+ characters)')
    if (opts.demo && !opts.receptionPassword) throw Error('Set RECEPTION_PASSWORD')
    if (opts.receptionPassword && opts.receptionPassword.length < 12) throw Error('RECEPTION_PASSWORD must be 12+ characters')
    const admin = await passwordHash(opts.adminPassword)
    const desk = opts.receptionPassword && await passwordHash(opts.receptionPassword)
    this.transaction(() => {
      this.run("INSERT INTO users(login,hash,role) VALUES ('admin',?,'admin')",admin)
      if (desk) this.run("INSERT INTO users(login,hash,role) VALUES ('reception',?,'reception')",desk)
      const hotel: Hotel = {
        hotelName:opts.demo?'Atlas Grand Hotel':'NovaOS', logo:'', background:'', receptionPhone:'100',
        wifi:{ssid:opts.demo?'Atlas Guest':'',password:'',security:'nopass'},
        weather:{city:'Tashkent',latitude:41.2995,longitude:69.2401}, playlistUrl:'', epgUrl:'', currency:'сум',
        screensaverMinutes:5, nightFrom:'23:00', nightTo:'07:00', kitchenFrom:'00:00', kitchenTo:'00:00', keepAccounts:[], today:[], spa:[], city:[]
      }
      if (opts.demo) seed(this,hotel)
      this.save(hotel)
    })
  }
}

function demoDates(s:Store) {
  for (const [room,guest,offset] of [['101','Алина Каримова',2],['102','James Walker',0],['201','Dilshod Aliyev',-1]] as const)
    s.run('UPDATE rooms SET checkoutDate=? WHERE number=? AND guest=? AND version=0',hotelDay(s.now(),offset),room,guest)
}

function seed(s: Store, h: Hotel) {
  h.today = [{id:randomUUID(),title:'Завтрак',place:'Ресторан, 1 этаж',time:'07:00–10:30'},
    {id:randomUUID(),title:'Живая музыка',place:'Терраса',time:'20:00'}]
  h.spa = [{id:randomUUID(),title:'Классический массаж',price:350000,hours:'10:00–21:00',image:''}]
  h.city = [{id:randomUUID(),title:'Сквер Амира Темура',description:'Прогулка по центру Ташкента',distance:'1,2 км',
    mapUrl:'https://www.openstreetmap.org/?mlat=41.311&mlon=69.279'}]
  for (const [number,guest,language,checkout] of [
    ['101','Алина Каримова','ru','12:00'], ['102','James Walker','en','14:00'], ['103','','ru',''],
    ['201','Dilshod Aliyev','uz','11:30'], ['202','','ru','']
  ]) s.run('INSERT INTO rooms(number,stayId,guest,language,checkout) VALUES(?,?,?,?,?)',number,randomUUID(),guest,language,checkout)
  demoDates(s)
  // Static demo snapshots expire just like a disconnected TV. They have no working token.
  for (const [room,status,alarm] of [['101','clean','07:30'],['102','clean',''],['102','failed',''],
      ['103','clean',''],['201','unavailable','']]) {
    s.run(`INSERT INTO devices(room,model,sdk,android,owner,lastSeen,status,failed,alarm,demo) VALUES(?,?,?,?,?,?,?,?,?,1)`,
      room,'Android TV',31,'12',Number(status!=='unavailable'),s.now()-(room==='201'?3600000:0),
      status,status==='failed'?'["Netflix"]':'[]',alarm)
  }
  for (const row of [['Завтраки','Nonushtalar','Breakfast'],['Основные блюда','Asosiy taomlar','Main courses'],['Напитки','Ichimliklar','Drinks']])
    s.run('INSERT INTO categories(name,nameUz,nameEn) VALUES(?,?,?)',...row)
  for (const row of [
    [1,'Омлет с зеленью','Ko‘katli omlet','Omelette with herbs','Три яйца, сливки, тост','Uchta tuxum, qaymoq, tost','Three eggs, cream, toast',45000,1],
    [1,'Сырники','Sirniki','Cottage cheese pancakes','Сметана, ягодный соус','Smetana, mevali sous','Sour cream, berry sauce',52000,1],
    [2,'Плов','Osh','Plov','Баранина, рис девзира, морковь','Qo‘y go‘shti, devzira guruchi, sabzi','Lamb, devzira rice, carrots',85000,1],
    [2,'Лосось на гриле','Grilda losos','Grilled salmon','Овощи, лимонный соус','Sabzavotlar, limonli sous','Vegetables, lemon sauce',160000,0],
    [3,'Зелёный чай','Ko‘k choy','Green tea','Чайник 600 мл','Choynak 600 ml','600 ml pot',18000,1],
    [3,'Капучино','','','250 мл','','',28000,1]
  ]) s.run(`INSERT INTO dishes(category,name,nameUz,nameEn,description,descriptionUz,descriptionEn,price,available)
    VALUES(?,?,?,?,?,?,?,?,?)`,...row)
  s.run(`INSERT INTO orders(room,stayId,clientId,lines,total,currency,created,delivery,status)
    SELECT number,stayId,?,?,?,?,?,'console','done' FROM rooms WHERE number='101'`, randomUUID(),
    JSON.stringify([{id:2,name:'Сырники',price:52000,quantity:2}]),104000,h.currency,s.now())
}
