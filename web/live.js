import {useState,useEffect} from 'react'

export function read(key,fallback){
  try{return JSON.parse(localStorage.getItem(key)) ?? fallback}catch{return fallback}
}
export function save(key,value){
  try{localStorage.setItem(key,JSON.stringify(value))}catch{}
}
export async function request(path,data,token){
  const response=await fetch('/api/'+(path.startsWith('auth/')||path==='matches'?path:'matches/demo/'+path),{
    headers:{...(token?{Authorization:'Bearer '+token}:{}),...(data?{'Content-Type':'application/json'}:{})},
    ...(data?{method:'POST',body:JSON.stringify(data)}:{}),signal:AbortSignal.timeout(12000)
  })
  const result=await response.json().catch(()=>({}))
  if(!response.ok)throw Object.assign(new Error(result.error||'Could not complete request. Try again.'),{status:response.status})
  return result
}

export const mergeChat=(a,b)=>Array.from(new Map([...a,...b].map(x=>[x.id,x])).values())
  .sort((x,y)=>x.timestamp-y.timestamp).slice(-60)

export function useMatch(){
  const [balls,setBalls]=useState(()=>read('score',[]))
  const [status,setStatus]=useState('Connecting')
  const [messages,setMessages]=useState([])
  const [leaders,setLeaders]=useState([])
  const [recaps,setRecaps]=useState(()=>read('recaps',[]))
  const [retry,setRetry]=useState(0)
  const [alerts,setAlerts]=useState(()=>read('alerts',false)&&window.Notification?.permission==='granted')
  useEffect(()=>{
    let socket,timer,stopped=false,wait=600,seq=0,heartbeat
    function connect(){
      if(stopped)return
      socket=new WebSocket((location.protocol==='https:'?'wss':'ws')+'://'+location.host+'/ws?matchId=demo&since='+seq)
      socket.onopen=()=>{
        if(stopped)return
        setStatus('Live')
        wait=600
        request('chat').then(items=>setMessages(old=>mergeChat(old,items))).catch(()=>{})
        request('leaderboard').then(setLeaders).catch(()=>{})
        request('recaps').then(setRecaps).catch(()=>{})
        resetTimer()
      }
      function resetTimer(){
        clearTimeout(heartbeat)
        heartbeat=setTimeout(()=>socket.close(),9500)
      }
      socket.onmessage=event=>{
        const data=JSON.parse(event.data)
        if(data.type==='ball'){
          if(data.seq<=seq)return
          if(data.seq!==seq+1){socket.close();return}
          resetTimer()
          seq=data.seq
          setBalls(old=>[...old.slice(-59),data])
          if(data.wicket && read('alerts',false) && Date.now()-data.timestamp<5000 && window.Notification?.permission==='granted'){
            const options={body:data.commentary,icon:'/ball.svg',tag:'wicket-'+data.seq}
            if(navigator.serviceWorker?.controller)navigator.serviceWorker.ready.then(r=>r.showNotification('Wicket!',options))
            else try{new Notification('Wicket!',options)}catch{}
          }
        }
        if(data.type==='commentary')setBalls(old=>old.map(b=>b.seq===data.seq?{...b,commentary:data.commentary}:b))
        if(data.type==='chat')setMessages(old=>mergeChat(old,[data]))
        if(data.type==='leaderboard')setLeaders(data.leaderboard)
        if(data.type==='recap')setRecaps(old=>[data,...old.filter(x=>x.seq!==data.seq)].slice(0,2))
      }
      socket.onclose=e=>{
        clearTimeout(heartbeat)
        if(!stopped)later(e.code===1007?init:connect)
      }
    }
    function later(fn){
      setStatus(navigator.onLine?'Reconnecting':'Offline')
      timer=setTimeout(fn,wait)
      wait=Math.min(wait*2,8000)
    }
    async function init(){
      try{
        const [match]=await request('matches')
        if(stopped)return
        seq=match.seq
        setBalls(match.recent)
        connect()
      }catch{if(!stopped)later(init)}
    }
    init()
    const refresh=()=>{
      if(stopped||socket?.readyState===WebSocket.OPEN||socket?.readyState===WebSocket.CONNECTING)return
      clearTimeout(timer)
      if(seq)connect()
      else init()
    }
    const offline=()=>{setStatus('Offline');socket?.close()}
    window.addEventListener('online',refresh)
    window.addEventListener('offline',offline)
    return ()=>{
      stopped=true
      clearTimeout(heartbeat)
      clearTimeout(timer)
      socket?.close()
      window.removeEventListener('online',refresh)
      window.removeEventListener('offline',offline)
    }
  },[retry])
  useEffect(()=>{if(balls.length)save('score',balls)},[balls])
  useEffect(()=>save('recaps',recaps),[recaps])
  return {balls,status,messages,setMessages,leaders,setLeaders,recaps,alerts,setAlerts,retry:()=>setRetry(x=>x+1)}
}
