import {spawn} from 'node:child_process'
import {setTimeout as pause} from 'node:timers/promises'
import {randomUUID} from 'node:crypto'

const BASE_URL='http://127.0.0.1:8095'
const ADMIN_EMAIL='fixture-'+randomUUID()+'@example.test'
const ADMIN_PASSWORD=randomUUID()
const env={...process.env,BASE_URL,ADMIN_EMAIL,ADMIN_PASSWORD,PORT:'8095',SERVER_ADDRESS:'127.0.0.1',
  MONGODB_URI:'mongodb://127.0.0.1:27017/krikbuzz_checks?serverSelectionTimeoutMS=4000'}
const server=spawn('java',['-XX:TieredStopAtLevel=1','-Xmx192m','-jar','target/krikbuzz-1.0.0.jar'],{env,stdio:'inherit'})
try{
  for(let i=0;i<90;i++){
    if(server.exitCode!==null)throw Error('Test server exited')
    if(await fetch(BASE_URL+'/api/health').then(r=>r.ok).catch(()=>false))break
    if(i===89)throw Error('Server did not start')
    await pause(500)
  }
  const tests=spawn(process.execPath,['--test','tests/contract.test.mjs'],{env,stdio:'inherit'})
  process.exitCode=await new Promise(resolve=>tests.on('exit',code=>resolve(code??1)))
}finally{server.kill()}
