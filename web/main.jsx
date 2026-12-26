import React,{useEffect,useState,useRef} from 'react'
import {createRoot} from 'react-dom/client'
import {Bell,BellRing,Radio,Trophy,Sparkles,UserRound,X,Mic,Send,LockKeyhole,Target,MessageCircle,Check,ArrowRight,Info,LogOut,WifiOff} from 'lucide-react'
import '@fontsource-variable/inter/index.css'
import './style.css'
import {read,save,request,useMatch,mergeChat} from './live'
import {Score,Feed} from './Score'

function Modal({close,children}){
  const ref=useRef()
  useEffect(()=>{const dialog=ref.current;dialog.showModal();return ()=>dialog.close()},[])
  return <dialog ref={ref} aria-labelledby="dialog-title" onCancel={close} onClick={e=>{if(e.target===ref.current)close()}}>
    <div className="inside"><button className="close" onClick={close} aria-label="Close"><X/></button>{children}</div>
  </dialog>
}
function Account({session,finish}){
  const [signup,setSignup]=useState(false),[error,setError]=useState(''),[busy,setBusy]=useState(false)
  async function submit(e){
    e.preventDefault()
    setBusy(true);setError('')
    try{finish(await request('auth/'+(signup?'signup':'login'),Object.fromEntries(new FormData(e.target))))}
    catch(err){setError(err.message);setBusy(false)}
  }
  if(session)return <><h2 id="dialog-title">{session.user.name}</h2><p>{session.user.email}</p>
    <button className="primary" onClick={async()=>{await request('auth/logout',{},session.token).catch(()=>{});finish(null)}}><LogOut/>Sign out</button></>
  return <form className="account" onSubmit={submit}>
    <h2 id="dialog-title">{signup?'Create your account':'Sign in'}</h2><p>Join the chat and earn points for predictions.</p>
    {signup&&<label>Name<input name="name" autoComplete="name" maxLength="40" required/></label>}
    <label>Email<input type="email" name="email" autoComplete="email" required/></label>
    <label>Password<input type="password" name="password" placeholder="At least 8 characters" minLength="8" autoComplete={signup?'new-password':'current-password'} required/></label>
    <ErrorLine text={error}/><button disabled={busy} className="primary">{busy?'Please wait…':signup?'Create account':'Sign in'}</button>
    <button type="button" className="link" onClick={()=>{setSignup(!signup);setError('')}}>{signup?'Already a fan? Sign in':'New here? Create an account'}</button>
  </form>
}
function ErrorLine({text}){return text?<p role="alert" className="error">{text}</p>:null}

function Predict({b,session,login,online,update}){
  const [choice,choose]=useState(''),[picks,setPicks]=useState([]),[busy,setBusy]=useState(false),[error,fail]=useState(''),[help,toggle]=useState(false)
  const {round,innings,over}=b.next
  const current=picks.find(p=>p.round===round&&p.innings===innings&&p.over===over)
  const token=session?.token
  const settled=b.score.legalBalls%6===0&&b.legal||b.score.finished
  useEffect(()=>{choose('');fail('')},[round,innings,over,token])
  useEffect(()=>{
    let active=true
    if(!token){setPicks([]);return}
    request('predictions',null,token).then(list=>{if(active)setPicks(list)}).catch(e=>{if(active)fail(e.message)})
    return ()=>{active=false}
  },[round,innings,over,token,settled,online])
  async function lock(){
    if(!session)return login()
    setBusy(true);fail('')
    try{
      const p=await request('predictions',{round,innings,over,bucket:choice},token)
      setPicks(old=>[...old,p])
      request('leaderboard').then(update).catch(()=>{})
    }catch(e){if(e.status===401)login();else fail(e.message)}
    finally{setBusy(false)}
  }
  const points=picks.filter(x=>x.round===b.round).reduce((n,x)=>n+(x.points||0),0)
  return <section className="card predict" id="predict">
    <h2><Target/>Predict the next over<button className="help" aria-label="How predictions work" aria-expanded={help} onClick={()=>toggle(!help)}><Info size={17}/></button></h2>
    {help&&<p className="helptext">Choose once before the first ball. Earn 10 points for the right range or 3 for the adjacent range. Scores reset each match.</p>}
    <p>How many runs in <b>{innings!==b.innings?(innings===1?'India’s ':'Australia’s '):''}over {over}</b>?</p>
    <div className="options">{['0-5','6-10','11+'].map(x=><button key={x} disabled={!!current||busy} aria-pressed={(current?.bucket||choice)===x} onClick={()=>choose(x)}>{x.replace('-','–')}</button>)}</div>
    <button className="primary" onClick={lock} disabled={!online||!!current||busy||(!choice&&!!session)}>{current?<><Check/>Prediction locked</>:<><LockKeyhole/>{busy?'Locking…':'Lock prediction'}</>}</button>
    <ErrorLine text={error}/><small>{session?<><Trophy size={14}/>{points} points this match</>:'10 pts for a correct pick · 3 pts for a close one'}</small>
  </section>
}
function Chat({messages,setMessages,session,login,online}){
  const [message,write]=useState(''),[busy,wait]=useState(false),[error,fail]=useState('')
  const list=useRef()
  useEffect(()=>{const el=list.current;el.scrollTop=el.scrollHeight},[messages])
  async function send(e){
    e.preventDefault()
    if(!session)return login()
    if(!message.trim())return
    wait(true);fail('')
    try{
      const data=await request('chat',{text:message.trim()},session.token)
      setMessages(old=>mergeChat(old,[data]));write('')
    }catch(e){if(e.status===401)login();else fail(e.message)}
    finally{wait(false)}
  }
  return <section className="card chat" id="chat">
    <h2><MessageCircle/>Fan chat{online&&<span className="chatlive"><i/>Live</span>}</h2>
    <div className="messages" ref={list} role="log" aria-label="Fan messages">
      {messages.length===0&&<div className="empty"><MessageCircle size={32}/><b>Start the conversation</b>Share your take on the match.</div>}
      {messages.map(m=><div className="msg" key={m.id}><span className={'avatar a'+(m.name.charCodeAt(0)%5)}>{m.name.split(' ').map(x=>x[0]).join('').slice(0,2).toUpperCase()}</span>
        <div><b>{m.name}</b><time>{m.userId.startsWith('demo:')?'Demo':new Date(m.timestamp).toLocaleTimeString([],{hour:'2-digit',minute:'2-digit'})}</time><p>{m.text}</p></div>
      </div>)}
    </div>
    <ErrorLine text={error}/><form onSubmit={send} className="composer"><input value={message} maxLength="280" onChange={e=>write(e.target.value)} aria-label="Chat message" placeholder="Write a message…"/><button disabled={busy||!online||(!message.trim()&&!!session)} aria-label="Send message"><Send size={17}/></button></form>
  </section>
}
function Ask({ball}){
  const [q,write]=useState(''),[turns,update]=useState([]),[error,setError]=useState('')
  const [busy,wait]=useState(false),[listening,listen]=useState(false)
  const thread=useRef(null),input=useRef(null)
  const last=turns.at(-1)
  useEffect(()=>{if(thread.current)thread.current.scrollTop=thread.current.scrollHeight},[turns,busy])
  const recognition=useRef()
  const Speech=window.SpeechRecognition||window.webkitSpeechRecognition
  useEffect(()=>()=>recognition.current?.abort(),[])
  async function ask(text){
    const question=text.trim()
    if(!question||busy)return
    setError('');write('');wait(true)
    try{
      const {answer}=await request('ask',{question,previous:last?.answer})
      update(history=>[...history.slice(-7),{question,answer}])
    }catch(e){write(question);setError(e.message)}
    finally{wait(false);input.current?.focus()}
  }
  function speak(){
    if(listening){recognition.current.stop();return}
    const r=recognition.current=new Speech()
    r.lang='en-IN'
    r.onresult=e=>ask(e.results[0][0].transcript)
    r.onend=()=>listen(false)
    r.onerror=()=>setError('Couldn’t hear you. Check microphone access or type your question.')
    listen(true);r.start()
  }
  return <><h2 id="dialog-title"><Sparkles/>Ask the match</h2><p>Ask in your own words about players, teams or any over. Answers use this match’s recorded balls.</p>
    {!last&&<div className="prompts">{['Who is the top scorer?','Last 6 balls?', 'Who got out last?',
      ball?.first && !ball.score.finished ? 'What is the required run rate?' : 'What is the run rate?',
      'Who is on strike?',ball && `How many runs has ${ball.batter} scored?`
    ].filter(Boolean).map(x=><button key={x} disabled={busy} onClick={()=>ask(x)}>{x}</button>)}</div>}
    <div className="ask-thread" ref={thread} role="log" aria-label="Match questions">
      {turns.map(({question,answer},i)=><div key={i}><p className="question">{question}</p><p className="answer">{answer}</p></div>)}
      {busy&&<p>Checking the scorecard…</p>}
    </div>
    <form className="composer" onSubmit={e=>{e.preventDefault();ask(q)}}><input ref={input} aria-label="Ask the match" placeholder={last?'Ask a follow-up…':'Try “Kohli kitne run?”'} maxLength="500" readOnly={busy} required value={q} onChange={e=>write(e.target.value)}/>
      {Speech&&<button type="button" className="mic" aria-label="Ask by voice" onClick={speak}><Mic/></button>}<button disabled={busy} aria-label="Ask"><ArrowRight/></button></form>
    {(error||listening)&&<p role="status">{error||'Listening…'}</p>}</>
}
function Board({leaders,session}){
  return <><h2 id="dialog-title"><Trophy/>Leaderboard</h2><p>Prediction points for this match</p>
    {!leaders.length&&<p className="empty">No predictions yet. Make the first pick!</p>}
    {leaders.map((x,i)=><div className="leader" key={x.userId}><strong>{i+1}</strong><b>{x.name}{x.userId===session?.user.id?' (you)':''}</b><span>{x.points} pts</span></div>)}</>
}
function App(){
  const live=useMatch(),b=live.balls.at(-1)
  const [session,auth]=useState(()=>read('account',null)),[modal,open]=useState(''),[notice,setNotice]=useState('')
  const online=live.status==='Live'
  function finish(s){save('account',s);auth(s);open('')}
  function login(){if(session)finish(null);open('account')}
  async function bell(){
    let active=!live.alerts
    if(active&&(!window.Notification||await Notification.requestPermission()!=='granted')){
      setNotice('Enable notifications in a supported browser to get wicket alerts.')
    }else{
      live.setAlerts(active);save('alerts',active)
      setNotice(active?'Wicket alerts are on while the match is open.':'Wicket alerts are off.')
    }
    setTimeout(()=>setNotice(''),4200)
  }
  return <>
    <header><div className="wrap bar">
      <a className="brand" href="#top"><img src="/ball.svg" alt=""/>Krikbuzz<span>Live</span></a>
      <nav><a href="#top" aria-current="page"><Radio/>Match centre</a>
        <button onClick={()=>open('board')}><Trophy/>Leaderboard</button>
        <button onClick={()=>open('ask')}><Sparkles/>Ask the match</button>
      </nav>
      <div className="actions"><button className="bell" aria-label="Wicket alerts" aria-pressed={live.alerts} onClick={bell}>{live.alerts?<BellRing/>:<Bell/>}</button>
        <button className="signin" onClick={()=>open('account')}><UserRound/><span>{session?.user.name||'Sign in'}</span></button></div>
    </div></header>
    <main className="wrap">
      <h1 className="sr">India vs Australia live match centre</h1>
      {!online&&<div className="status" role="status"><WifiOff/>{b?'Last saved score · ':''}{live.status}… <button onClick={live.retry}>Retry</button></div>}
      {b&&<><div className="column"><Score balls={live.balls} status={live.status}/><Feed balls={live.balls} recaps={live.recaps}/></div>
        <aside><Predict b={b} session={session} login={login} online={online} update={live.setLeaders}/><Chat {...live} session={session} login={login} online={online}/></aside></>}
    </main>
    {notice&&<div className="toast" role="status">{notice}</div>}
    {modal&&<Modal close={()=>open('')}>{modal==='account'?<Account session={session} finish={finish}/>:modal==='board'?<Board leaders={live.leaders} session={session}/>:<Ask ball={b}/>}</Modal>}
  </>
}
createRoot(document.getElementById('root')).render(<App/>)
if(import.meta.env.PROD&&'serviceWorker' in navigator)navigator.serviceWorker.register('/sw.js').catch(()=>{})
