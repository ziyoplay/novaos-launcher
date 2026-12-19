import {existsSync,writeFileSync} from 'node:fs'
import {randomBytes} from 'node:crypto'
import {loadEnvFile} from 'node:process'
import {execFile} from 'node:child_process'

if (!existsSync('.env') && !process.env.ADMIN_PASSWORD) {
  const password=()=>randomBytes(15).toString('base64url')
  writeFileSync('.env',[
    'HOST=127.0.0.1','PORT=3000','DEMO=true','ADMIN_PASSWORD='+password(),
    'RECEPTION_PASSWORD='+password(),'TELEGRAM_BOT_TOKEN=','TELEGRAM_CHAT_ID=',''
  ].join('\n'),{flag:'wx',mode:0o600})
}
if (existsSync('.env')) loadEnvFile('.env')
if (process.env.DEMO==='true' && process.env.HOST==='127.0.0.1' && process.stdout.isTTY) {
  console.log('Демо · начальные пароли из server/.env')
  console.log('admin     ',process.env.ADMIN_PASSWORD)
  console.log('reception ',process.env.RECEPTION_PASSWORD)
}
await import('./src/index.ts')
if (process.platform==='win32' && process.argv.includes('--open')) {
  const url='http://localhost:'+Number(process.env.PORT||3000)
  execFile('explorer.exe',[url],{windowsHide:true},err=>{
    if (err) console.log('Откройте '+url)
  })
}
