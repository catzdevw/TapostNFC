import { useCallback, useEffect, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { SiteLayout } from '../components/SiteLayout'
import { api, ApiError } from '../lib/api'
import type { CardDetail, CardPage, CardStatus, InvitationPreview, StockBatch, TapostCard } from './CardTypes'

function Warning({error,success}:{error:string;success:string}) {
  return <div className="space-y-3" aria-live="polite">
    {error&&<p role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{error}</p>}
    {success&&<p role="status" className="rounded-xl border border-neutral-200 bg-neutral-50 p-4 text-sm text-neutral-700">{success}</p>}
  </div>
}
function Status({value}:{value:CardStatus}) {
  return <span className="inline-flex rounded-full border border-neutral-300 bg-neutral-50 px-3 py-1 text-xs font-semibold">{value.replaceAll('_',' ')}</span>
}
const instructions=['Choose a registered blank NTAG213 card','Copy the permanent card URL',
  'Print the physical card artwork and matching QR','Open NFC Tools on a compatible phone',
  'Write the URL as NFC URI record','Read back the actual written NFC value',
  'Scan the QR independently and compare the destination',
  'Record both tests and pass final QA','Invite the correct verified customer to activate']
function AdminStep({title,children}:{title:string;children:ReactNode}) {
  return <section className="rounded-2xl border border-neutral-200 p-5 sm:p-7">
    <h3 className="font-semibold">{title}</h3><div className="mt-4">{children}</div>
  </section>
}
export function AdminCardsPage(){
  const [batch,setBatch]=useState<StockBatch[]>([])
  const [selectedBatch,setSelectedBatch]=useState('')
  const [batchRef,setBatchRef]=useState('')
  const [supplier,setSupplier]=useState('')
  const [quantity,setQuantity]=useState(5)
  const [list,setList]=useState<CardPage|null>(null)
  const [page,setPage]=useState(0)
  const [detail,setDetail]=useState<CardDetail|null>(null)
  const [error,setError]=useState('')
  const [message,setMessage]=useState('')
  const [busy,setBusy]=useState(false)
  const [qaType,setQaType]=useState<'NFC_READBACK'|'QR_SCAN'>('NFC_READBACK')
  const [observed,setObserved]=useState('')
  const [passed,setPassed]=useState(true)
  const [notes,setNotes]=useState('')
  const [recipient,setRecipient]=useState('')
  const load=useCallback(async(selectedId?:string)=>{
    const [b,c]=await Promise.all([
      api.get<StockBatch[]>('/admin/cards/batches'),
      api.get<CardPage>('/admin/cards?page='+page+'&size=20'),
    ])
    setBatch(b);setList(c)
    if(selectedId)setDetail(await api.get<CardDetail>('/admin/cards/'+selectedId))
  },[page])
  useEffect(()=>{void load().catch(()=>setError('Unable to load card records.'))},[load])
  async function run(action:()=>Promise<void>){
    setBusy(true);setError('');setMessage('')
    try{await action()}catch(e){setError(e instanceof ApiError?e.message:'Unable to complete card operation.')}
    finally{setBusy(false)}
  }
  async function action(path:string,payload:unknown,success:string){
    if(!detail)return
    const id=detail.card.id
    await run(async()=>{
      await api.post('/admin/cards/'+id+path,payload)
      await load(id);setMessage(success)
    })
  }
  async function createBatch(e:FormEvent){
    e.preventDefault()
    await run(async()=>{
      const b=await api.post<StockBatch>('/admin/cards/batches',{
        reference:batchRef,supplier,quantityReceived:quantity})
      setSelectedBatch(b.id);setBatchRef('');await load()
      setMessage('Demo batch registered.')
    })
  }
  async function register(e:FormEvent){
    e.preventDefault()
    if(!selectedBatch){setError('Choose a batch.');return}
    await run(async()=>{
      const c=await api.post<TapostCard>('/admin/cards',{batchId:selectedBatch,demo:true})
      await load(c.id)
      setMessage('Demo card identity generated. Print and encode only after QA planning.')
    })
  }
  const card=detail?.card
  const step=(actionName:string,caption:string)=>{
    if(!card)return null
    return <button type="button" disabled={busy}
      className="btn-outline" onClick={()=>void action('/provisioning',{action:actionName,notes},caption)}>
      {caption}</button>
  }
  return <SiteLayout><main className="container-pad py-12 sm:py-20">
    <div className="flex flex-wrap items-end justify-between gap-4">
      <div><p className="text-xs font-bold uppercase tracking-[.2em] text-neutral-500">Admin / Card operations</p>
        <h1 className="mt-4 text-4xl font-semibold tracking-[-.06em]">NFC Card Provisioning</h1>
        <p className="mt-3 max-w-3xl text-sm leading-7 text-neutral-600">Demo cards only. This workflow does not verify payments or authorize commercial shipment.</p></div>
      <Link to="/admin" className="btn-outline">Admin overview</Link>
    </div>
    <div className="mt-7"><Warning error={error} success={message}/></div>
    <div className="mt-9 grid gap-6 lg:grid-cols-2">
      <form onSubmit={createBatch} className="rounded-3xl border border-neutral-200 p-6">
        <h2 className="text-xl font-semibold">1. Register blank card batch</h2>
        <div className="mt-5 grid gap-4">
          <label className="form-label">Batch reference<input className="form-field mt-2" required minLength={3} maxLength={50}
            value={batchRef} onChange={e=>setBatchRef(e.target.value.toUpperCase())} placeholder="BATCH-BOHOL-01"/></label>
          <label className="form-label">Supplier<input className="form-field mt-2" required maxLength={160}
            value={supplier} onChange={e=>setSupplier(e.target.value)}/></label>
          <label className="form-label">Blank NTAG213 cards received<input className="form-field mt-2" type="number" min={1} max={10000}
            value={quantity} onChange={e=>setQuantity(Number(e.target.value))}/></label>
          <button className="btn-primary" disabled={busy}>Register demo batch</button>
        </div>
      </form>
      <form onSubmit={register} className="rounded-3xl border border-neutral-200 p-6">
        <h2 className="text-xl font-semibold">2. Generate permanent card identity</h2>
        <p className="mt-3 text-sm text-neutral-600">Each card gets a random permanent token, inventory reference and matching printable QR.</p>
        <label className="form-label mt-6">Available batch
          <select className="form-field mt-2" required value={selectedBatch} onChange={e=>setSelectedBatch(e.target.value)}>
            <option value="">Choose a batch</option>
            {batch.map(b=><option key={b.id} value={b.id}>{b.reference} · {b.quantityReceived} blanks</option>)}
          </select>
        </label>
        <button className="btn-primary mt-5" disabled={busy}>Generate demo card</button>
      </form>
    </div>
    <div className="mt-10 grid gap-8 lg:grid-cols-[1fr_1.2fr]">
      <section className="rounded-3xl border border-neutral-200 p-6">
        <h2 className="text-xl font-semibold">Card records</h2>
        <p className="mt-2 text-sm text-neutral-500">{list?.totalElements??0} card records</p>
        <div className="mt-5 divide-y divide-neutral-200">
          {list?.content.map(c=><button type="button" key={c.id} onClick={()=>void run(async()=>{
              setDetail(await api.get<CardDetail>('/admin/cards/'+c.id));setObserved(c.canonicalUrl)
            })}
            className={'flex w-full items-center justify-between gap-3 py-4 text-left hover:bg-neutral-50 '+
              (card?.id===c.id?'font-bold':'')}>
            <span><span className="block text-sm">{c.reference}</span><span className="text-xs text-neutral-500">{c.batchReference} · {c.demo?'DEMO':'LIVE'}</span></span>
            <Status value={c.status}/>
          </button>)}
          {!list?.content.length&&<p className="py-8 text-sm text-neutral-500">No cards registered.</p>}
        </div>
        <div className="mt-5 flex items-center justify-between gap-3 text-sm">
          <button type="button" className="btn-outline" disabled={page===0} onClick={()=>setPage(p=>p-1)}>Previous</button>
          <span>Page {page+1} / {Math.max(1,list?.totalPages??1)}</span>
          <button type="button" className="btn-outline" disabled={!list||page>=list.totalPages-1} onClick={()=>setPage(p=>p+1)}>Next</button>
        </div>
      </section>
      <section className="space-y-5">
        {!card?<div className="rounded-3xl border border-neutral-200 p-10 text-sm text-neutral-600">Select a card to open the provisioning checklist and audit history.</div>:<>
          <div className="rounded-3xl border border-neutral-200 p-6">
            <div className="flex flex-wrap justify-between gap-3"><div><p className="text-xs font-semibold tracking-widest text-neutral-500">PHYSICAL CARD</p><h2 className="mt-2 text-2xl font-semibold">{card.reference}</h2></div><Status value={card.status}/></div>
            <p className="mt-5 break-all text-sm font-medium">{card.canonicalUrl}</p>
            <div className="mt-5 flex flex-wrap gap-3">
              <button type="button" className="btn-outline" onClick={()=>void navigator.clipboard.writeText(card.canonicalUrl)}>Copy permanent URL</button>
              <a className="btn-primary" href={'/api/v1/admin/cards/'+card.id+'/qr'} download="straightup-qr.png">Download QR PNG</a>
            </div>
            <p className="mt-4 text-xs leading-6 text-neutral-500">Program this exact URL in NFC Tools and print its generated QR. Token and encoded URL are immutable after registration.</p>
          </div>
          <AdminStep title="3. Manual provisioning checklist">
            <ol className="list-inside list-decimal space-y-2 text-sm leading-7 text-neutral-700">
              {instructions.map(item=><li key={item}>{item}</li>)}
            </ol>
            <div className="mt-5"><label className="form-label" htmlFor="card-notes">Administrator notes</label>
              <textarea id="card-notes" className="form-field" maxLength={300} value={notes} onChange={e=>setNotes(e.target.value)}/></div>
            <div className="mt-5 flex flex-wrap gap-2">
              {card.status==='IN_STOCK'&&step('RESERVE','Reserve blank')}
              {card.status==='RESERVED'&&step('PRINT','Record printing complete')}
              {card.status==='PRINTED'&&step('ENCODE','Record NFC encoding complete')}
              {(card.status==='ENCODED'||card.status==='QA_PASSED')&&step('REWORK','Start new QA cycle')}
              {card.status==='ENCODED'&&step('FINAL_PASS','Finalize QA (both checks required)')}
            </div>
          </AdminStep>
          <AdminStep title="4. Record independent NFC and QR tests">
            <p className="mb-4 text-sm leading-7 text-neutral-600">Read back NFC Tools and scan the printed QR with another phone. A PASS requires the observed destination to match the permanent URL exactly.</p>
            <form onSubmit={e=>{e.preventDefault();void action('/qa',{testType:qaType,passed,observedUrl:observed,notes},'Physical test recorded.')}} className="space-y-4">
              <label className="form-label">Test type<select className="form-field mt-2" value={qaType} onChange={e=>setQaType(e.target.value as 'NFC_READBACK'|'QR_SCAN')}>
                <option value="NFC_READBACK">NFC readback</option><option value="QR_SCAN">QR scan</option></select></label>
              <label className="form-label">Observed destination URL<input className="form-field mt-2" maxLength={256} value={observed} onChange={e=>setObserved(e.target.value)}/></label>
              <label className="flex items-center gap-3 text-sm"><input type="checkbox" className="accent-black" checked={passed} onChange={e=>setPassed(e.target.checked)}/> Test passed on physical hardware</label>
              <button disabled={busy||card.status!=='ENCODED'} className="btn-primary">Record test evidence</button>
            </form>
            <div className="mt-5 divide-y divide-neutral-200 text-xs">{detail.qa.map((qa,i)=><p className="py-3" key={i}>
              {qa.testType} · QA cycle {qa.qaCycle} · Admin {qa.adminId.slice(0,8)} · {qa.passed&&qa.matched?'MATCH':'FAILED'} · {new Date(qa.at).toLocaleString()}</p>)}</div>
          </AdminStep>
          <AdminStep title="5. Issue private email-bound invitation">
            <form onSubmit={e=>{e.preventDefault();void action('/issue-activation',{email:recipient},'Activation invitation sent.')}} className="space-y-4">
              <label className="form-label">Customer account email<input className="form-field mt-2" required type="email" value={recipient} onChange={e=>setRecipient(e.target.value)}/></label>
              <button disabled={busy||!['QA_PASSED','ASSIGNED'].includes(card.status)} className="btn-primary">Send or reissue invitation</button>
            </form>
            {card.status==='ASSIGNED'&&<button type="button" className="btn-outline mt-4" disabled={busy}
              onClick={()=>void action('/revoke-activation',{},'Outstanding invitation revoked.')}>Revoke invitation</button>}
            <p className="mt-3 text-xs leading-6 text-neutral-500">The raw secret is sent only by SMTP. Customers must sign in and confirm manually.</p>
          </AdminStep>
          <AdminStep title="6. Safety and audit">
            <p className="text-sm text-neutral-600">Disabling is irreversible. To replace a lost card, issue a new card with a new permanent identity.</p>
            <div className="mt-4 flex flex-wrap gap-2">
              <button type="button" disabled={busy||['DISABLED','LOST','REPLACED'].includes(card.status)}
                className="btn-outline" onClick={()=>{if(window.confirm('Disable this physical card permanently?'))void action('/disable',{status:'DISABLED'},'Card disabled.')}}>Disable</button>
              <button type="button" disabled={busy||['DISABLED','LOST','REPLACED'].includes(card.status)}
                className="btn-outline" onClick={()=>{if(window.confirm('Mark this card LOST?'))void action('/disable',{status:'LOST'},'Card marked lost.')}}>Mark lost</button>
            </div>
            <h3 className="mt-8 font-semibold">Append-only event history</h3>
            <ol className="mt-3 divide-y divide-neutral-200 text-sm">{detail.history.map(e=><li key={e.id} className="py-3">
              <span className="font-semibold">{e.type.replaceAll('_',' ')}</span>
              <span className="ml-3 text-xs text-neutral-500">{new Date(e.at).toLocaleString()}</span>
              <p className="text-xs text-neutral-600">{e.before??'NEW'} → {e.after??'—'} · {e.details} · Actor {e.actorId?e.actorId.slice(0,8):'SYSTEM'}</p>
            </li>)}</ol>
          </AdminStep>
        </>}
      </section>
    </div>
  </main></SiteLayout>
}

export function MyCardsPage(){
  const [cards,setCards]=useState<TapostCard[]>([])
  const [loading,setLoading]=useState(true)
  const [error,setError]=useState('')
  const [message,setMessage]=useState('')
  const [busy,setBusy]=useState(false)
  async function reload(){setCards(await api.get<TapostCard[]>('/me/cards'))}
  useEffect(()=>{void reload().catch(()=>setError('Unable to load your cards.')).finally(()=>setLoading(false))},[])
  async function disable(id:string,status:'LOST'|'DISABLED') {
    if(!window.confirm('This action permanently disables your physical card. Continue?'))return
    setBusy(true);setError('');setMessage('')
    try{await api.post('/me/cards/'+id+'/disable',{status});await reload();setMessage('Card disabled. It will no longer resolve for visitors.')}
    catch(e){setError(e instanceof ApiError?e.message:'Unable to disable card.')}
    finally{setBusy(false)}
  }
  return <SiteLayout><main className="container-pad max-w-6xl py-12 sm:py-20">
    <div className="flex flex-wrap justify-between gap-4"><div>
      <p className="text-xs font-bold uppercase tracking-widest text-neutral-500">Customer workspace</p>
      <h1 className="mt-4 text-4xl font-semibold tracking-[-.06em]">My StraightUp Cards</h1>
      <p className="mt-3 text-sm text-neutral-600">Manage every card linked to your digital profile. Disabling one card does not affect others.</p></div>
      <Link to="/dashboard" className="btn-outline">Back to dashboard</Link></div>
    <div className="mt-7"><Warning error={error} success={message}/></div>
    {loading?<p className="mt-8" role="status">Loading cards…</p>:cards.length===0?
      <div className="mt-10 rounded-3xl border border-neutral-200 p-10">
        <h2 className="text-xl font-semibold">No cards activated yet</h2>
        <p className="mt-3 text-sm leading-7 text-neutral-600">Your cards will appear after you accept an invitation delivered to your verified email address. A public card scan is never an ownership claim.</p>
        <Link to="/dashboard/profile" className="btn-outline mt-6">Check my digital profile</Link>
      </div>:
      <div className="mt-9 grid gap-6 md:grid-cols-2">{cards.map(c=><article key={c.id} className="rounded-3xl border border-neutral-200 p-6">
        <div className="flex justify-between gap-3"><h2 className="text-xl font-semibold">{c.reference}</h2><Status value={c.status}/></div>
        <p className="mt-3 text-xs text-neutral-500">{c.demo?'Demonstration card':'StraightUp card'} · {c.chipType}</p>
        <p className="mt-4 break-all text-sm">{c.canonicalUrl}</p>
        <p className="mt-3 text-xs text-neutral-600">Linked profile ID: {c.profileId}</p>
        {c.activatedAt&&<p className="mt-2 text-xs text-neutral-500">Activated {new Date(c.activatedAt).toLocaleString()}</p>}
        {c.status==='ACTIVE'&&<img alt={'QR code for '+c.reference} className="mt-4 h-36 w-36 rounded-xl border border-neutral-200 p-2"
          src={'/api/v1/me/cards/'+c.id+'/qr'}/>}
        <div className="mt-6 flex flex-wrap gap-2">
          {c.status==='ACTIVE'&&<a href={'/api/v1/me/cards/'+c.id+'/qr'} className="btn-outline" download="straightup-card-qr.png">Download QR</a>}
          {c.status==='ACTIVE'&&<button type="button" className="btn-outline" disabled={busy} onClick={()=>void disable(c.id,'LOST')}>Report lost</button>}
          {c.status==='ACTIVE'&&<button type="button" className="btn-outline" disabled={busy} onClick={()=>void disable(c.id,'DISABLED')}>Disable card</button>}
        </div>
        {c.status!=='ACTIVE'&&<p className="mt-4 text-sm text-neutral-600">This card is inactive. Contact StraightUp support for a replacement.</p>}
      </article>)}</div>}
  </main></SiteLayout>
}

const savedKey='tapost:pending-activation'
function initialSecret(){
  if(typeof window==='undefined' || typeof sessionStorage==='undefined')return ''
  const token=new URLSearchParams(window.location.search).get('token')
  if(token && /^[A-Za-z0-9_-]{43}$/.test(token)) {
    sessionStorage.setItem(savedKey,token)
    return token
  }
  return sessionStorage.getItem(savedKey)||''
}
export function ActivatePage(){
  const {account,loading}=useAuth()
  const navigate=useNavigate()
  const [secret,setSecret]=useState(initialSecret)
  const [preview,setPreview]=useState<InvitationPreview|null>(null)
  const [error,setError]=useState('')
  const [busy,setBusy]=useState(false)
  const [activated,setActivated]=useState(false)
  useEffect(()=>{if(window.location.search)window.history.replaceState(null,'',window.location.pathname)},[])
  async function review(e?:FormEvent){
    e?.preventDefault();if(!secret)return
    setBusy(true);setError('')
    try{setPreview(await api.post<InvitationPreview>('/activations/preview',{token:secret}))}
    catch(e){setError(e instanceof ApiError?e.message:'This invitation cannot be verified.')}
    finally{setBusy(false)}
  }
  async function confirm(){
    setBusy(true);setError('')
    try{
      await api.post<TapostCard>('/activations/redeem',{token:secret})
      sessionStorage.removeItem(savedKey);setSecret('');setActivated(true)
      navigate('/dashboard/cards',{replace:true})
    }catch(e){setError(e instanceof ApiError?e.message:'Unable to activate this card.')}
    finally{setBusy(false)}
  }
  return <SiteLayout><main className="container-pad flex min-h-[68vh] justify-center py-16">
    <div className="w-full max-w-xl rounded-3xl border border-neutral-200 p-7 sm:p-10">
      <p className="text-xs font-bold uppercase tracking-widest text-neutral-500">Private activation invitation</p>
      <h1 className="mt-4 text-3xl font-semibold tracking-[-.05em]">Activate your StraightUp card</h1>
      <p className="mt-4 text-sm leading-7 text-neutral-600">Your invitation is linked to one card and one email. Simply tapping a card never transfers ownership.</p>
      <div className="mt-6"><Warning error={error} success={activated?'Card successfully activated.':''}/></div>
      {loading?<p role="status" className="mt-7">Checking session…</p>:!account?
      <div className="mt-7 rounded-xl bg-neutral-100 p-6">
        <p className="text-sm leading-7">Sign in with the email that received this invitation. Your invitation is kept temporarily in this browser tab and is removed after activation.</p>
        <div className="mt-5 flex flex-wrap gap-3"><Link className="btn-primary" to="/login">Sign in</Link><Link className="btn-outline" to="/register">Create account</Link></div>
      </div>:
      <>
        <div className="mt-6 rounded-xl bg-neutral-100 p-5 text-sm">
          <strong>Signed in:</strong> {account.email}
          <p className="mt-2">{account.emailVerified?'Email verified':'Verify your email before activating your card.'}</p>
        </div>
        {!account.emailVerified&&<Link className="btn-outline mt-4" to="/verify-email">Verify email</Link>}
        <form onSubmit={e=>void review(e)} className="mt-6 space-y-4">
          {!secret&&<label className="form-label">Invitation secret<input className="form-field mt-2" required
            value={secret} onChange={e=>{setSecret(e.target.value);sessionStorage.setItem(savedKey,e.target.value)}}/></label>}
          <button type="submit" className="btn-outline" disabled={busy||!secret||!account.emailVerified}>{busy?'Checking…':'Review activation request'}</button>
        </form>
        {preview&&<div className="mt-6 rounded-xl border border-neutral-200 p-5">
          <h2 className="text-lg font-semibold">Confirm ownership</h2>
          <dl className="mt-4 space-y-3 text-sm"><div><dt className="text-neutral-500">Card reference</dt><dd className="font-semibold">{preview.reference}</dd></div>
            <div><dt className="text-neutral-500">Recipient</dt><dd>{preview.recipientEmail}</dd></div>
            <div><dt className="text-neutral-500">Expires</dt><dd>{new Date(preview.expiresAt).toLocaleString()}</dd></div>
            <div><dt className="text-neutral-500">Primary profile</dt><dd>{preview.hasPrimaryProfile?'Ready':'Create a profile first'}</dd></div></dl>
          {!preview.hasPrimaryProfile&&<Link to="/dashboard/profile" className="btn-outline mt-5">Create primary profile</Link>}
          <button type="button" className="btn-primary mt-6 w-full" disabled={busy||!preview.hasPrimaryProfile}
            onClick={()=>void confirm()}>{busy?'Activating…':'I confirm ownership — activate card'}</button>
          <p className="mt-3 text-xs leading-6 text-neutral-500">This confirmation consumes the one-time secret; it will never auto-activate from an email link.</p>
        </div>}
      </>}
    </div>
  </main></SiteLayout>
}
