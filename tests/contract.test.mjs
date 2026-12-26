import test from 'node:test'
import assert from 'node:assert/strict'
import {WebSocket} from 'ws'

const base=process.env.BASE_URL||'http://127.0.0.1:8095'
const route='/api/matches/demo'
async function api(path,body,token,expect=200){
  const res=await fetch(base+path,{
    headers:{'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},
    ...(body==null?{}:{method:'POST',body:JSON.stringify(body)})
  })
  const data=await res.json()
  assert.equal(res.status,expect,JSON.stringify(data).slice(0,200))
  return data
}
function listen(since,count,limit=16000){
  return new Promise((resolve,reject)=>{
    const ws=new WebSocket(base.replace(/^http/,'ws')+'/ws?matchId=demo&since='+since)
    const rows=[]
    const timer=setTimeout(()=>{ws.terminate();reject(Error('timeout'))},limit)
    ws.on('error',reject)
    ws.on('message',buf=>{
      const ball=JSON.parse(buf)
      if(ball.type!=='ball')return
      rows.push({seq:ball.seq,latency:Date.now()-ball.timestamp})
      if(rows.length>=count){clearTimeout(timer);ws.close();resolve(rows)}
    })
  })
}
test('homepage serves the built React application and its assets',async()=>{
  const home=await fetch(base+'/')
  assert.equal(home.status,200,'Missing homepage. Run npm run build before packaging the server.')
  assert.match(home.headers.get('content-type'),/text\/html/)
  const html=await home.text()
  assert.match(html,/id="root"/)
  const assets=Array.from(html.matchAll(/(?:src|href)="(\/assets\/[^"]+\.(?:js|css))"/g),m=>m[1])
  for(const ext of ['.js','.css'])assert.ok(assets.some(path=>path.endsWith(ext)),ext+' asset missing')
  for(const path of assets){
    const res=await fetch(base+path)
    assert.equal(res.status,200,path)
    assert.match(res.headers.get('content-type'),path.endsWith('.js')?/javascript/:/text\/css/)
    assert.ok((await res.text()).length>0,path)
  }
})
test('health, replay and fan-out to 50 clients',async()=>{
  assert.deepEqual(await api('/api/health'),{status:'ok'})
  const [match]=await api('/api/matches')
  assert.equal(match.id,'demo')
  assert.equal(match.recent.at(-1).seq,match.seq)
  assert.deepEqual(match.recent.at(-1).score,match.score)
  assert.deepEqual(await api(route+'/balls?since=-1',null,null,400),
    {error:'Use a non-negative sequence number.'})
  assert.ok(Array.isArray(await api(route+'/recaps')))
  const history=await api(route+'/balls?since='+(match.seq-8))
  assert.deepEqual(history.balls.slice(0,8).map(b=>b.seq),Array.from({length:8},(_,i)=>match.seq-7+i))
  const start=Date.now()
  const batches=await Promise.all(Array.from({length:50},()=>listen(match.seq-8,12)))
  console.log('All clients through eight replayed balls (ms)',Math.max(...batches.map(b=>b[7].latency))+history.balls[7].timestamp-start)
  for(const batch of batches)assert.deepEqual(batch.map(b=>b.seq),Array.from({length:12},(_,i)=>match.seq-7+i))
  const latency=Math.max(...batches.flatMap(b=>b.slice(-3).map(r=>r.latency)))
  console.log('Maximum server-to-client latency, last 3 deliveries x 50 clients (ms)',latency)
  assert.ok(latency<1000)
  const last=batches[0].at(-1).seq
  await new Promise(resolve=>setTimeout(resolve,5200))
  assert.deepEqual((await listen(last,3)).map(b=>b.seq),[last+1,last+2,last+3])
})
test('free-form match questions, delivery history and player follow-ups',async()=>{
  const ask=async(question,previous)=>(await api(route+'/ask',{question,previous})).answer
  assert.match(await ask('whts the scroe now'),/India|Australia/)
  const player=await ask('rohitt sharma kitne run')
  assert.match(player,/Rohit Sharma/)
  assert.match(await ask('and his strike rate?',player),/Rohit Sharma/)
  assert.match(await ask('last 6 balls?'),/legal ball/)
  assert.match(await ask('what happend at 0.1?'),/0\.1/)
  assert.match(await ask('Mitchell runs?'),/Marsh or Mitchell Starc/)
  assert.match(await ask('who won the toss?'),/recorded balls/)
})
test('auth, pick uniqueness, chat, rate limit, moderation and grounded answers',async()=>{
  const fan={email:crypto.randomUUID()+'@example.test',password:crypto.randomUUID(),name:'Test Fan',role:'admin'}
  const {user}=await api('/api/auth/signup',fan)
  assert.equal(user.role,'fan')
  assert.deepEqual(Object.keys(user).sort(),['email','id','name','role'])
  await api('/api/auth/signup',fan,null,409)
  const {token}=await api('/api/auth/login',{email:fan.email,password:fan.password})
  await api(route+'/simulate',{},token,403)
  await api(route+'/simulate',{},null,401)
  await api(route+'/predictions',{innings:1,over:0,bucket:'6-10'},token,409)
  let [match]=await api('/api/matches')
  while(match.score.legalBalls%6===0||match.score.legalBalls%6>3){
    await listen(match.seq,1)
    ;[match]=await api('/api/matches')
  }
  const pick={...match.next,bucket:'6-10'}
  const attempts=await Promise.all([1,2].map(()=>fetch(base+route+'/predictions',{method:'POST',headers:{'Content-Type':'application/json',Authorization:'Bearer '+token},body:JSON.stringify(pick)})))
  assert.deepEqual(attempts.map(r=>r.status).sort(),[200,409])
  const mine=await api(route+'/predictions',null,token)
  assert.equal(mine.length,1)
  assert.equal(mine[0].bucket,pick.bucket)
  assert.equal(mine[0].userId,user.id)
  const top=await api(route+'/ask',{question:'Who is the top scorer?'})
  assert.match(top.answer,/runs|scored yet/)
  assert.match((await api(route+'/ask',{question:'Who wins tomorrow?'})).answer,/recorded balls/)
  await api(route+'/chat',{text:'You are an idiot'},token,422)
  const ws=new WebSocket(base.replace(/^http/,'ws')+'/ws?matchId=demo&since='+match.seq)
  const delivered=new Promise((resolve,reject)=>{
    const timer=setTimeout(()=>{ws.terminate();reject(Error('chat not delivered'))},9000)
    ws.on('message',buf=>{
      const data=JSON.parse(buf)
      if(data.type==='chat'&&data.userId===user.id){clearTimeout(timer);ws.close();resolve(data)}
    })
  })
  await new Promise(resolve=>ws.once('open',resolve))
  for(let i=0;i<5;i++)await api(route+'/chat',{text:'Great shot!'},token)
  const message=await delivered
  assert.equal(message.text,'Great shot!')
  await api(route+'/chat',{text:'Great shot!'},token,429)
  const messages=await api(route+'/chat')
  assert.ok(messages.some(row=>row.id===message.id))
  assert.ok(messages.every((row,i)=>i===0||row.timestamp>=messages[i-1].timestamp))
  assert.ok(Array.isArray(await api(route+'/leaderboard')))
  await api('/api/auth/logout',{},token)
  await api(route+'/predictions',pick,token,401)
})

test('admin simulation, lock on first delivery and award on close',{skip:!process.env.ADMIN_EMAIL||base!=='http://127.0.0.1:8095'},async()=>{
  const {token:admin}=await api('/api/auth/login',{email:process.env.ADMIN_EMAIL,password:process.env.ADMIN_PASSWORD})
  const {token,user}=await api('/api/auth/signup',{name:'Score check',email:crypto.randomUUID()+'@example.test',password:crypto.randomUUID()})
  const {token:late}=await api('/api/auth/signup',{name:'Late pick',email:crypto.randomUUID()+'@example.test',password:crypto.randomUUID()})
  // Place the pick early in an over to avoid racing the scheduled delivery.
  let match
  do {
    match=await api(route+'/simulate',{},admin)
  } while(match.over>=19||match.score.wickets>7||match.score.legalBalls%6!==2)
  const target={...match.next,bucket:'0-5'}
  await api(route+'/predictions',target,token)
  let checked=false
  let cursor=match.seq
  for(let i=0;i<24;i++){
    await api(route+'/simulate',{},admin)
    // Include any scheduler ticks between admin requests in the scoring oracle.
    for(const b of (await api(route+'/balls?since='+cursor)).balls){
      cursor=b.seq
      if(b.innings!==target.innings||b.over!==target.over)continue
      if(!checked){
        await api(route+'/predictions',target,late,409)
        checked=true
      }
      if(b.score.finished||b.legal&&b.score.legalBalls%6===0){
        const row=(await api(route+'/leaderboard')).find(x=>x.userId===user.id)
        assert.equal(row.points,b.overRuns<=5?10:b.overRuns<=10?3:0)
        return
      }
    }
  }
  assert.fail('Did not reach end of over')
})
