import React,{useState} from 'react'
import {MapPin,ChevronDown,Radio,AlignLeft,ListFilter} from 'lucide-react'

function Flag({team}){
  return team==='India'?<svg className="flag" viewBox="0 0 36 24">
    <path fill="#fff" d="M0 0h36v24H0z"/><path fill="#ff952d" d="M0 0h36v8H0z"/><path fill="#15914d" d="M0 16h36v8H0z"/>
    <g stroke="#152568" strokeWidth=".45"><circle cx="18" cy="12" r="3.45" fill="none"/>{Array.from({length:12},(_,i)=><path key={i} d="M18 8.7v6.6" transform={'rotate('+i*15+' 18 12)'}/>)}</g>
  </svg>:<svg className="flag" viewBox="0 0 36 24">
    <path fill="#103798" d="M0 0h36v24H0z"/><path stroke="white" strokeWidth="3" d="M0 0l17 11M0 11L17 0"/>
    <path stroke="#e52636" strokeWidth="1" d="M0 0l17 11M0 11L17 0"/><path stroke="white" strokeWidth="4" d="M8.5 0v11M0 5.5h17"/><path stroke="#e52636" strokeWidth="2" d="M8.5 0v11M0 5.5h17"/>
    {[[8,17,1.6],[26,4,1],[21,10,1],[31,9,1],[26,19,1],[28,13,.55]].map(([x,y,r])=><path key={y} transform={'translate('+x+' '+y+') scale('+r+')'} fill="white" d="M0-2.5.6-1 2-1.5 1.1 0 2 .9.6 1 1 2.4 0 1.5-1.2 2.4-.9.9-2 1-1.1 0-2-1.6-.5-1Z"/>)}
  </svg>
}
function Outcome({value}){
  return <span className={'outcome o'+value}>{value}</span>
}
function situation(b){
  const s=b.score
  if(!b.first)return s.finished?'Australia need '+(s.runs+1)+' to win':'India elected to bat first'
  const diff=b.first.runs-s.runs
  if(!s.finished)return 'Australia need '+(diff+1)+' from '+(120-s.legalBalls)+' balls'
  return diff===0?'Match tied':diff>0?'India won by '+diff+' runs':'Australia won by '+(10-s.wickets)+' wickets'
}
export function Score({balls,status}){
  const b=balls.at(-1),s=b.score
  const over=balls.filter(x=>x.round===b.round&&x.innings===b.innings&&x.over===b.over)
  const left=6-over.filter(x=>x.legal).length
  return <section className="card score">
    <div className="stadium">
      <div className="meta"><span className={status==='Live'?'live':'live lost'}><i/>{status}</span><b>T20</b><span className="dot">•</span>Demo match<span className="venue"><MapPin size={15}/>Wankhede Stadium, Mumbai</span></div>
      <div aria-live="polite" aria-atomic="true" className="scorelines">
        {[s,b.first].map((side,i)=><div key={i} className={'team team'+i}>
          <Flag team={side?.team}/><strong>{side?.team||'Australia'}</strong>
          {side?<><b>{side.runs}/{side.wickets}</b><span>({side.overs}<span className="unit"> ov</span>)</span></>:<span>Yet to bat</span>}
        </div>)}
      </div>
      <div className="situation"><span>CRR <b>{s.runRate.toFixed(2)}</b></span><span>{situation(b)}</span>{s.freeHit&&!s.finished&&<b className="free">Free hit</b>}</div>
    </div>
    <div className="over"><b>This over</b><div className="outcomes">{over.map(x=><Outcome key={x.seq} value={x.outcome}/>)}{!s.finished&&Array.from({length:Math.max(0,left)},(_,i)=><span key={'blank'+i} className="pending"/>)}</div><strong>{b.overRuns} {b.overRuns===1?'run':'runs'}</strong></div>
  </section>
}
const rate=(n,d,k)=>d?(n*k/d).toFixed(2):'–'
function Table({s}){
  return <div className="table"><h3>{s.team} <span>{s.runs}/{s.wickets} ({s.overs} ov)</span></h3>
    <table><thead><tr>{['Batting','R','B','4s','6s','SR'].map(h=><th key={h}>{h}</th>)}</tr></thead><tbody>
      {s.batters.map((b,i)=>b.balls||i===s.striker||i===s.partner?<tr key={b.name}><td>{b.name}{i===s.striker&&!s.finished?' *':''}<small>{b.out?'out':'not out'}</small></td><td><b>{b.runs}</b></td><td>{b.balls}</td><td>{b.fours}</td><td>{b.sixes}</td><td>{rate(b.runs,b.balls,100)}</td></tr>:null)}
    </tbody></table><p>Extras <b>{s.extras}</b></p>
    <table><thead><tr>{['Bowling','O','R','W','Econ'].map(h=><th key={h}>{h}</th>)}</tr></thead><tbody>
      {s.bowlers.map(b=><tr key={b.name}><td>{b.name}</td><td>{Math.floor(b.balls/6)}.{b.balls%6}</td><td>{b.runs}</td><td>{b.wickets}</td><td>{rate(b.runs,b.balls,6)}</td></tr>)}
    </tbody></table>
  </div>
}
export function Feed({balls,recaps}){
  const [tab,setTab]=useState('Commentary'),[filter,setFilter]=useState('All balls')
  const latest=balls.at(-1)
  const shown=[...balls].reverse().filter(b=>filter==='All balls'||(filter==='Wickets'?b.wicket:['4','6'].includes(b.outcome)))
  return <section className="card feed" id="feed">
    <div className="tabs">{[['Commentary',Radio],['Scorecard',AlignLeft]].map(([t,Icon])=><button key={t} aria-pressed={tab===t} onClick={()=>setTab(t)}><Icon/>{t}</button>)}
      {tab==='Commentary'&&<label className="filter"><ListFilter size={15}/><select aria-label="Filter commentary" value={filter} onChange={e=>setFilter(e.target.value)}>{['All balls','Boundaries','Wickets'].map(x=><option key={x}>{x}</option>)}</select><ChevronDown size={14}/></label>}
    </div>
    {tab==='Scorecard'?<>
      {recaps.map(r=><details key={r.seq} className="recap" open={r.round===latest.round}>
        <summary>{r.round===latest.round?'':'Previous match · '}{r.team} recap · {r.score}</summary>
        <ul>{r.highlights.map(line=><li key={line}>{line}</li>)}</ul>
      </details>)}
      <Table s={latest.score}/>{latest.first&&<Table s={latest.first}/>}</>:<>
      {!shown.length&&<p className="empty">No {filter.toLowerCase()} in the recent deliveries.</p>}
      {shown.map((b,i)=><React.Fragment key={b.seq}>
        {b.score.finished&&<div className="endover"><b>{b.score.team} innings complete</b> · {situation(b)}</div>}
        {b.legal&&b.score.legalBalls%6===0&&<div className="endover"><b>End of over {b.over}</b> · {b.overRuns} runs <strong>{b.score.team==='India'?'IND':'AUS'} {b.score.runs}/{b.score.wickets}</strong></div>}
        <article className={i===0?'latest':''}>
          <time>{b.label}</time><Outcome value={b.outcome}/>
          <div><b>{b.bowler} to {b.batter}</b><p>{b.commentary}</p></div>
        </article>
      </React.Fragment>)}
    </>}
  </section>
}
