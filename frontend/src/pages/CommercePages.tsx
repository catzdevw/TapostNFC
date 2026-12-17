import { useCallback, useEffect, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { SiteLayout } from '../components/SiteLayout'
import { useAuth } from '../auth/AuthContext'
import { api, ApiError, csrfToken } from '../lib/api'
import type { OrderDetail, OrderRow, Page, Metrics, StockRow, CustomerOrder, PaymentRow } from './CommerceTypes'
import { peso, pretty } from './CommerceTypes'

const BOX='rounded-2xl border border-neutral-200 bg-white p-5 sm:p-6'
const navigation=[
  {to:'/admin',text:'Overview'}, {to:'/admin/orders',text:'Orders'},
  {to:'/admin/inventory',text:'Inventory'}, {to:'/admin/cards',text:'NFC Provisioning'}
]
function Frame({title,subtitle,children,admin=true}:{title:string;subtitle:string;
 children:ReactNode;admin?:boolean}){
  return <SiteLayout><main className="container-pad min-h-[68vh] py-10 sm:py-16">
    {admin?<nav aria-label="Operations navigation" className="mb-9 flex flex-wrap gap-2">
      {navigation.map(l=><Link key={l.to} to={l.to} className="rounded-full border border-neutral-300 px-4 py-2 text-xs font-semibold hover:bg-neutral-100">{l.text}</Link>)}
    </nav>:<Link className="text-sm font-semibold underline" to="/dashboard">Customer dashboard</Link>}
    <p className="mt-5 text-xs font-bold uppercase tracking-[.15em] text-neutral-500">{admin?'StraightUp / Operations':'My StraightUp'}</p>
    <h1 className="mt-2 text-3xl font-semibold tracking-[-.05em] sm:text-5xl">{title}</h1>
    <p className="mt-3 max-w-3xl text-sm leading-6 text-neutral-600">{subtitle}</p>
    <div className="mt-8">{children}</div>
  </main></SiteLayout>
}
function Feedback({error,message}:{error:string;message:string}){
  return <div aria-live="polite" className="space-y-3">
    {error&&<p role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{error}</p>}
    {message&&<p role="status" className="rounded-xl border border-neutral-200 p-4 text-sm">{message}</p>}
  </div>
}
function State({value}:{value:string}){
  return <span className="inline-flex whitespace-nowrap rounded-full border border-neutral-300 px-3 py-1 text-[11px] font-semibold tracking-wide">{pretty(value)}</span>
}
function Btn({children,disabled,onClick,primary=false,type='button'}:{children:ReactNode;disabled?:boolean;
 onClick?:()=>void;primary?:boolean;type?:'button'|'submit'}){
  return <button type={type} disabled={disabled} onClick={onClick}
    className={(primary?'btn-primary':'btn-outline')+' disabled:cursor-not-allowed disabled:opacity-40'}>{children}</button>
}
const Field=({label,value,set,type='text',required=false}:{label:string;value:string;set:(v:string)=>void;
 type?:string;required?:boolean})=><label className="block text-sm font-semibold">{label}
  <input className="form-field mt-2" required={required} value={value} type={type}
    onChange={e=>set(e.target.value)}/></label>
function Panel({title,children}:{title:string;children:ReactNode}){
  return <section className={BOX}><h2 className="mb-5 text-lg font-semibold">{title}</h2>{children}</section>
}
function Trail({events}:{events:OrderDetail['events']}){
  return <ol className="divide-y divide-neutral-200 text-sm">
    {events.map((e,i)=><li className="py-3" key={i}><div className="flex flex-wrap justify-between gap-3">
      <strong>{pretty(e.type)}</strong><time className="text-neutral-500">{new Date(e.at).toLocaleString()}</time>
    </div><p className="mt-1 text-neutral-600">{e.before?pretty(e.before)+' → ':''}{e.after?pretty(e.after):''} {e.details}</p></li>)}
    {!events.length&&<li className="py-4 text-neutral-500">No events recorded.</li>}
  </ol>
}
function OperationalSummary({counts}:{counts:Record<string,number>}){
  const keys=['PENDING_REVIEW','AWAITING_PAYMENT','PENDING_CONFIRMATION','IN_PRODUCTION',
    'CARDS_AWAITING_NFC','CARDS_AWAITING_QA','QA_BLOCKED','READY_TO_SHIP','SHIPPED','DELIVERED']
  return <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-5">
    {keys.map(key=><div className={BOX} key={key}>
      <p className="text-[11px] font-semibold uppercase tracking-wide text-neutral-500">{pretty(key)}</p>
      <p className="mt-4 text-3xl font-semibold tabular-nums">{counts[key]??0}</p>
    </div>)}</div>
}
export function OperationsDashboard(){
  const [data,setData]=useState<Metrics|null>(null)
  const [error,setError]=useState('')
  useEffect(()=>{api.get<Metrics>('/admin/dashboard').then(setData).catch(e=>setError(e instanceof Error?e.message:'Unable to load metrics.'))},[])
  return <Frame title="Operations overview" subtitle="Real-time order, payment, inventory and fulfillment counts from PostgreSQL.">
    <Feedback error={error} message=""/>
    {data?<OperationalSummary counts={data.counts}/>:<p role="status">Loading dashboard…</p>}
    <div className="mt-8 grid gap-4 sm:grid-cols-3">
      <Link className={BOX+' font-semibold hover:bg-neutral-50'} to="/admin/orders">Manage orders →</Link>
      <Link className={BOX+' font-semibold hover:bg-neutral-50'} to="/admin/inventory">Stock & allocation →</Link>
      <Link className={BOX+' font-semibold hover:bg-neutral-50'} to="/admin/cards">Physical NFC QA →</Link>
    </div>
    <p className="mt-7 text-xs text-neutral-500">Commercial issuance is separately gated. Dashboard counts are not evidence of verified funds or physical card QA.</p>
  </Frame>
}
export function AdminOrdersPage(){
  const [page,setPage]=useState(0),[search,setSearch]=useState(''),[state,setState]=useState('')
  const [draft,setDraft]=useState(''),[data,setData]=useState<Page<OrderRow>|null>(null)
  const [error,setError]=useState(''),[loading,setLoading]=useState(true)
  useEffect(()=>{
    let active=true;setLoading(true);setError('')
    api.get<Page<OrderRow>>('/admin/orders?page='+page+'&size=20&search='+encodeURIComponent(search)+
      '&state='+encodeURIComponent(state))
      .then(r=>{if(active)setData(r)}).catch(e=>{if(active)setError(e instanceof Error?e.message:'Unable to load orders.')})
      .finally(()=>{if(active)setLoading(false)})
    return()=>{active=false}
  },[page,search,state])
  return <Frame title="Order management" subtitle="Review genuine inquiries, verified payments and allocated NFC cards.">
    <form className="mb-6 flex flex-wrap gap-3" onSubmit={e=>{e.preventDefault();setPage(0);setSearch(draft)}}>
      <input aria-label="Search reference, buyer or email" placeholder="Search orders…" value={draft}
        onChange={e=>setDraft(e.target.value)} className="form-field max-w-sm"/>
      <select aria-label="Filter order status" className="form-field max-w-xs" value={state}
        onChange={e=>{setPage(0);setState(e.target.value)}}>
        <option value="">All statuses</option>
        {['PENDING_REVIEW','AWAITING_PAYMENT','PENDING_CONFIRMATION','PAID',
          'IN_PRODUCTION','QA_BLOCKED','READY_TO_SHIP','SHIPPED','DELIVERED','CANCELLED'].map(v=><option key={v} value={v}>{pretty(v)}</option>)}
      </select><Btn type="submit" primary>Search</Btn>
    </form>
    <Feedback error={error} message=""/>
    {loading?<p role="status" className="mt-6">Loading orders…</p>:
    <div className="overflow-x-auto rounded-2xl border border-neutral-200">
      <table className="w-full min-w-[950px] text-left text-sm">
        <thead className="bg-neutral-100 text-xs uppercase tracking-wide text-neutral-600"><tr>
          {['Reference','Buyer','Product / Qty','Quotation','Payment','Fulfillment','Allocated','Submitted'].map(v=>
            <th key={v} scope="col" className="px-4 py-4">{v}</th>)}</tr></thead>
        <tbody className="divide-y divide-neutral-200">
          {data?.content.map(o=><tr key={o.id} className="hover:bg-neutral-50">
            <td className="px-4 py-4 font-semibold"><Link className="underline underline-offset-4" to={'/admin/orders/'+o.id}>{o.reference}</Link></td>
            <td className="px-4 py-4">{o.customerName}<p className="text-xs text-neutral-500">{o.email}</p></td>
            <td className="px-4 py-4">{o.productCode} · {o.quantity}</td>
            <td className="px-4 py-4">{peso(o.totalCentavos)}</td>
            <td className="px-4 py-4"><State value={o.paymentStatus}/></td>
            <td className="px-4 py-4"><State value={o.fulfillmentStatus}/></td>
            <td className="px-4 py-4 tabular-nums">{o.allocatedCount} / {o.quantity}</td>
            <td className="px-4 py-4">{new Date(o.createdAt).toLocaleDateString()}</td>
          </tr>)}
        </tbody>
      </table>
      {!data?.content.length&&<p className="p-8 text-sm text-neutral-500">No orders match this filter.</p>}
    </div>}
    <div className="mt-5 flex items-center justify-between gap-4 text-sm">
      <Btn disabled={page===0||loading} onClick={()=>setPage(p=>p-1)}>Previous</Btn>
      <span>Page {page+1} of {Math.max(data?.totalPages??1,1)} · {data?.totalElements??0} orders</span>
      <Btn disabled={loading||!data||page>=data.totalPages-1} onClick={()=>setPage(p=>p+1)}>Next</Btn>
    </div>
  </Frame>
}
export function AdminInventoryPage(){
  const [rows,setRows]=useState<StockRow[]>([])
  const [reference,setReference]=useState(''),[supplier,setSupplier]=useState('')
  const [count,setCount]=useState('10'),[batch,setBatch]=useState('')
  const [message,setMessage]=useState(''),[error,setError]=useState(''),[busy,setBusy]=useState(false)
  const reload=useCallback(async()=>setRows(await api.get<StockRow[]>('/admin/inventory')),[])
  useEffect(()=>{void reload().catch(()=>setError('Inventory is unavailable.'))},[reload])
  async function transact(fn:()=>Promise<void>){
    setBusy(true);setError('');setMessage('')
    try{await fn();await reload()}catch(e){setError(e instanceof ApiError?e.message:'Unable to process inventory action.')}
    finally{setBusy(false)}
  }
  return <Frame title="Inventory" subtitle="Physical NTAG213 supplier batches, remaining blanks, production cards and stock discrepancies.">
    <Feedback error={error} message={message}/>
    <div className="mt-5 overflow-x-auto rounded-2xl border border-neutral-200">
      <table className="min-w-[800px] w-full text-left text-sm">
        <thead className="bg-neutral-100 text-xs uppercase"><tr>{['Batch','Mode','Received','Registered','Available','Reserved','Production','Terminal','Unregistered'].map(x=>
          <th className="p-4" key={x}>{x}</th>)}</tr></thead>
        <tbody>{rows.map(r=><tr key={r.id} className="border-t border-neutral-200">
          <td className="p-4 font-semibold">{r.reference}<p className="text-xs font-normal text-neutral-500">{r.supplier}</p></td>
          {[r.mode,r.received,r.registered,r.available,r.reserved,r.production,r.terminal,r.unregistered].map((v,i)=>
            <td key={i} className="p-4 tabular-nums">{v}</td>)}</tr>)}</tbody>
      </table>
      {!rows.length&&<p className="p-7 text-sm text-neutral-600">No batches registered.</p>}
    </div>
    <div className="mt-8 grid gap-5 lg:grid-cols-2">
      <Panel title="Commercial batch registration">
        <p className="mb-4 text-xs leading-6 text-neutral-600">Disabled unless domain ownership, business and operations approval have all been configured separately. Demo batches belong in the NFC provisioning workspace.</p>
        <form className="space-y-4" onSubmit={e=>{e.preventDefault();void transact(async()=>{
          await api.post('/admin/inventory/commercial-batches',{reference,supplier,quantityReceived:Number(count)})
          setMessage('Commercial batch registered under the approval gate.');setReference('');setSupplier('')
        })}}>
          <Field label="Batch reference" value={reference} set={setReference} required/>
          <Field label="Supplier" value={supplier} set={setSupplier} required/>
          <Field label="Physical blanks received" type="number" value={count} set={setCount} required/>
          <Btn type="submit" primary disabled={busy}>Register approved batch</Btn>
        </form>
      </Panel>
      <Panel title="Register a commercial physical card">
        <p className="mb-4 text-xs leading-6 text-neutral-600">Select a separately approved commercial batch. The permanent token and HTTPS origin cannot change after registration.</p>
        <form className="space-y-4" onSubmit={e=>{e.preventDefault();void transact(async()=>{
          await api.post('/admin/inventory/commercial-cards',{batchId:batch})
          setMessage('New permanent commercial card identity registered.')
        })}}>
          <select className="form-field" required aria-label="Commercial batch" value={batch}
            onChange={e=>setBatch(e.target.value)}><option value="">Select approved batch</option>
            {rows.filter(r=>r.mode==='COMMERCIAL'&&r.unregistered>0).map(r=>
              <option key={r.id} value={r.id}>{r.reference} · {r.unregistered} blanks</option>)}</select>
          <Btn primary type="submit" disabled={!batch||busy}>Register physical card</Btn>
          <Link className="ml-4 text-sm font-semibold underline" to="/admin/cards">Open NFC card QA</Link>
        </form>
      </Panel>
    </div>
  </Frame>
}
export function AdminOrderDetailPage(){
  const {id}=useParams(),navigate=useNavigate()
  const [detail,setDetail]=useState<OrderDetail|null>(null),[error,setError]=useState(''),[message,setMessage]=useState('')
  const [busy,setBusy]=useState(false)
  const [unit,setUnit]=useState(''),[shipping,setShipping]=useState('0'),[adjust,setAdjust]=useState('0')
  const [notes,setNotes]=useState('')
  const [fundsConfirmed,setFundsConfirmed]=useState(false),[refundConfirmed,setRefundConfirmed]=useState(false)
  const [courier,setCourier]=useState(''),[tracking,setTracking]=useState(''),[shipmentRef,setShipmentRef]=useState('')
  const reload=useCallback(async()=>{
    if(id)setDetail(await api.get<OrderDetail>('/admin/orders/'+id))
  },[id])
  useEffect(()=>{void reload().catch(()=>setError('Unable to load order details.'))},[reload])
  const update=async(endpoint:string,payload:unknown,confirmation?:string)=>{
    if(!id)return
    if(confirmation && !window.confirm(confirmation))return
    setBusy(true);setError('');setMessage('')
    try{
      await api.post('/admin/orders/'+id+endpoint,payload)
      await reload();setMessage('Action completed and recorded in the order audit trail.')
      setFundsConfirmed(false);setRefundConfirmed(false)
    }catch(e){setError(e instanceof ApiError?e.message:'Unable to complete action.')}
    finally{setBusy(false)}
  }
  if(!detail)return <Frame title="Order detail" subtitle="Private administrator workspace">
    <Feedback error={error} message={message}/><p role="status">Loading order…</p></Frame>
  const o=detail.order, pending=detail.payments.find(p=>p.reviewStatus==='PENDING')
  return <Frame title={'Order '+o.reference} subtitle="Financial approval, physical inventory and shipping are separately recorded and audited.">
    <div className="flex flex-wrap items-center justify-between gap-3"><div className="flex flex-wrap gap-2">
      <State value={o.fulfillmentStatus}/><State value={o.paymentStatus}/></div>
      <button className="text-sm font-semibold underline" onClick={()=>navigate('/admin/orders')}>Back to all orders</button></div>
    <div className="mt-5"><Feedback error={error} message={message}/></div>
    <div className="mt-6 grid gap-6 lg:grid-cols-[1.6fr_1fr]">
      <div className="space-y-6">
        <Panel title="Private customer inquiry">
          <dl className="grid gap-4 text-sm sm:grid-cols-2">
            {[
              ['Customer',o.customerName],['Email',o.email],['Phone',o.contactNumber],
              ['Product',o.productCode],['Quantity',String(o.quantity)],
              ['Business',o.businessName||'—'],['Delivery address',o.deliveryDetails],
              ['Customization',o.customizationPreferences],['Additional request',o.additionalMessage||'—']
            ].map(([label,val])=><div key={label}><dt className="text-xs font-semibold uppercase tracking-wide text-neutral-500">{label}</dt><dd className="mt-1 break-words">{val}</dd></div>)}
          </dl>
          {o.hasArtwork&&<a className="btn-outline mt-5" href={'/api/v1/admin/orders/'+o.id+'/artwork'} target="_blank" rel="noopener noreferrer">Review private artwork</a>}
        </Panel>
        <Panel title="1. Quotation history (PHP)">
          <p className="mb-4 text-xs text-neutral-500">Unit prices, shipping and adjustments are stored as integer centavos in immutable versioned records.</p>
          {detail.quotes.map(q=><div key={q.version} className="mb-3 rounded-xl border border-neutral-200 p-4 text-sm">
            <div className="flex justify-between gap-3"><strong>Quote v{q.version}</strong><strong>{peso(q.totalCentavos)}</strong></div>
            <p className="mt-2 text-neutral-600">{q.quantity} × {peso(q.unitCentavos)} + shipping {peso(q.shippingCentavos)}
              {q.adjustmentCentavos!==0?' · adjustment '+peso(q.adjustmentCentavos):''}</p>
            <p className="mt-1 text-xs text-neutral-500">{q.notes}</p>
          </div>)}
          {o.fulfillmentStatus==='PENDING_REVIEW'&&<form className="mt-4 grid gap-4 sm:grid-cols-2" onSubmit={e=>{
            e.preventDefault();void update('/quotation',{
              unitCentavos:Number(unit),shippingCentavos:Number(shipping),adjustmentCentavos:Number(adjust),notes})
          }}>
            <Field label="Unit price (centavos)" value={unit} set={setUnit} type="number" required/>
            <Field label="Shipping (centavos)" value={shipping} set={setShipping} type="number" required/>
            <Field label="Adjustment (centavos, signed)" value={adjust} set={setAdjust} type="number" required/>
            <Field label="Internal note" value={notes} set={setNotes}/>
            <div className="sm:col-span-2"><Btn primary disabled={busy} type="submit">Save versioned quote</Btn>
              <span className="ml-3 text-xs text-neutral-500">No floating-point totals are sent.</span></div>
          </form>}
          {o.fulfillmentStatus==='PENDING_REVIEW'&&<div className="mt-5"><Btn primary disabled={busy||o.quoteVersion===0}
            onClick={()=>void update('/approve',{},'Approve this quote and email payment instructions?')}>
            Approve quotation & request payment</Btn></div>}
        </Panel>
        <Panel title="2. Payment claims and manual verification">
          <p className="mb-4 text-xs text-neutral-600">A submitted receipt is not proof of settled funds. Only confirm after checking the actual financial provider or bank.</p>
          {detail.payments.map((p:PaymentRow)=><div key={p.id} className="mb-3 rounded-xl border border-neutral-200 p-4 text-sm">
            <div className="flex flex-wrap items-center justify-between gap-3"><strong>{p.method} · {p.reference}</strong><State value={p.reviewStatus}/></div>
            <p className="mt-2">Claimed {peso(p.claimedCentavos)} · {new Date(p.createdAt).toLocaleString()}</p>
            {p.hasProof&&<a href={'/api/v1/admin/orders/'+o.id+'/payments/'+p.id+'/proof'}
              target="_blank" rel="noopener noreferrer" className="mt-3 inline-block text-sm font-semibold underline">View private proof (not settlement verification)</a>}
            {p.reviewNotes&&<p className="mt-3 text-xs text-neutral-500">{p.reviewNotes}</p>}
          </div>)}
          {pending&&o.paymentStatus==='PENDING_CONFIRMATION'&&<>
            <label className="mt-5 flex gap-3 text-sm font-medium"><input type="checkbox" checked={fundsConfirmed}
              onChange={e=>setFundsConfirmed(e.target.checked)}/>I independently verified the exact amount and reference in the actual bank/provider.</label>
            <Field label="Review notes" value={notes} set={setNotes}/>
            <div className="mt-4 flex flex-wrap gap-3">
              <Btn primary disabled={!fundsConfirmed||busy} onClick={()=>void update('/verify-payment',
                {submissionId:pending.id,notes,fundsConfirmed:true},'Confirm external settled funds? This creates an audited PAID record.')}>Mark verified paid</Btn>
              <Btn disabled={busy} onClick={()=>void update('/reject-payment',
                {submissionId:pending.id,notes,fundsConfirmed:false},'Reject this claim and allow resubmission?')}>Reject claim</Btn>
            </div>
          </>}
        </Panel>
        <Panel title="3. Card allocation and physical QA">
          <p className="mb-4 text-sm text-neutral-600">{detail.cards.length} / {o.quantity} allocated. Only paid orders can reserve commercial stock; every card needs independent NFC and QR QA.</p>
          <div className="flex flex-wrap gap-2">
            {o.paymentStatus==='PAID'&&['AWAITING_PAYMENT','IN_PRODUCTION','QA_BLOCKED'].includes(o.fulfillmentStatus)&&<>
              <Btn disabled={busy||detail.cards.length>0} primary onClick={()=>void update('/reserve-cards',{},
                'Reserve the exact purchased quantity using locked inventory?')}>Reserve cards</Btn>
              <Btn disabled={busy||!detail.cards.length} onClick={()=>void update('/release-reservations',{},
                'Release only unprinted card reservations?')}>Release unprinted reservations</Btn></>}
            {o.fulfillmentStatus==='IN_PRODUCTION'&&<Btn disabled={busy}
              onClick={()=>void update('/qa-blocked',{notes},'Record a QA block?')}>Mark QA blocked</Btn>}
            {['IN_PRODUCTION','QA_BLOCKED'].includes(o.fulfillmentStatus)&&<Btn disabled={busy} primary
              onClick={()=>void update('/ready-to-ship',{},'Confirm all allocated cards passed NFC and QR QA?')}>Ready to ship</Btn>}
            <Link className="btn-outline" to="/admin/cards">Open card provisioning & QA</Link>
          </div>
          <ul className="mt-4 space-y-2 text-xs text-neutral-600">{detail.cards.map(card=><li key={card} className="break-all rounded-xl border p-3">Allocated card: {card}</li>)}</ul>
        </Panel>
        <Panel title="4. Shipment and delivery">
          {detail.shipment?<div className="text-sm">
            <strong>{detail.shipment.courier} · {detail.shipment.reference}</strong>
            <p className="mt-2">Shipped {new Date(detail.shipment.shippedAt).toLocaleString()}</p>
            {detail.shipment.trackingUrl&&<a href={detail.shipment.trackingUrl} rel="noopener noreferrer"
              target="_blank" className="mt-3 inline-block font-semibold underline">Carrier tracking</a>}
            {detail.shipment.deliveredAt&&<p className="mt-3">Delivered {new Date(detail.shipment.deliveredAt).toLocaleString()}</p>}
          </div>:<p className="text-sm text-neutral-500">Nothing dispatched yet.</p>}
          {o.fulfillmentStatus==='READY_TO_SHIP'&&<form className="mt-5 space-y-4" onSubmit={e=>{
            e.preventDefault();void update('/ship',{courier,reference:shipmentRef,trackingUrl:tracking,notes},
              'Authorize physical dispatch and record shipping?')}} >
            <Field label="Courier / delivery method" value={courier} set={setCourier} required/>
            <Field label="Shipment reference" value={shipmentRef} set={setShipmentRef} required/>
            <Field label="HTTPS tracking URL (optional)" value={tracking} set={setTracking}/>
            <Btn primary type="submit" disabled={busy}>Record dispatch</Btn>
          </form>}
          {o.fulfillmentStatus==='SHIPPED'&&<div className="mt-5"><Field label="Delivery confirmation notes" value={notes} set={setNotes}/>
            <div className="mt-4"><Btn primary disabled={busy||!notes.trim()}
              onClick={()=>void update('/deliver',{notes},'Confirm actual delivery, not merely shipment?')}>Confirm delivered</Btn></div>
          </div>}
        </Panel>
      </div>
      <aside className="space-y-6">
        <Panel title="Current operational state">
          <dl className="space-y-3 text-sm">
            <div className="flex justify-between"><dt>Quote</dt><dd className="font-semibold">{peso(o.totalCentavos)}</dd></div>
            <div className="flex justify-between"><dt>Version</dt><dd>v{o.quoteVersion}</dd></div>
            <div className="flex justify-between"><dt>Payment</dt><dd><State value={o.paymentStatus}/></dd></div>
            <div className="flex justify-between"><dt>Fulfillment</dt><dd><State value={o.fulfillmentStatus}/></dd></div>
          </dl>
          <div className="mt-6 border-t border-neutral-200 pt-5">
            <Field label="Reason / operator notes" value={notes} set={setNotes}/>
            {o.paymentStatus==='PAID'&&['AWAITING_PAYMENT','IN_PRODUCTION','QA_BLOCKED'].includes(o.fulfillmentStatus)&&<>
              <label className="mt-4 flex items-center gap-3 text-xs">
                <input type="checkbox" checked={refundConfirmed} onChange={e=>setRefundConfirmed(e.target.checked)}/>
                I verified the full refund settled externally.
              </label><div className="mt-3"><Btn disabled={!refundConfirmed||busy}
                onClick={()=>void update('/refund',{notes,confirmedExternally:true},
                  'Record a confirmed full external refund? This cannot be undone.')}>Record full refund</Btn></div>
            </>}
            {['PENDING_REVIEW','AWAITING_PAYMENT','IN_PRODUCTION','QA_BLOCKED'].includes(o.fulfillmentStatus)&&
              <div className="mt-3"><Btn disabled={busy||!notes.trim()||['PAID','PENDING_CONFIRMATION'].includes(o.paymentStatus)}
                onClick={()=>void update('/cancel',{notes,confirmedExternally:false},
                  'Cancel this order? Inventory and payment rules are enforced by the server.')}>Cancel order</Btn></div>}
          </div>
        </Panel>
        <Panel title="Immutable order timeline"><Trail events={detail.events}/></Panel>
        <Panel title="Financial event ledger"><Trail events={detail.paymentEvents}/></Panel>
      </aside>
    </div>
  </Frame>
}

export function CustomerOrdersPage(){
  const [rows,setRows]=useState<CustomerOrder[]>([])
  const [selected,setSelected]=useState<OrderDetail|null>(null)
  const [reference,setReference]=useState(''),[secret,setSecret]=useState('')
  const [error,setError]=useState(''),[message,setMessage]=useState(''),[busy,setBusy]=useState(false)
  const [method,setMethod]=useState(''),[paymentReference,setPaymentReference]=useState('')
  const [proof,setProof]=useState<File|null>(null),[methods,setMethods]=useState<string[]>([])
  const [instructions,setInstructions]=useState('')
  const reload=useCallback(async()=>setRows(await api.get<CustomerOrder[]>('/me/orders')),[])
  useEffect(()=>{
    void reload().catch(()=>setError('Unable to load orders.'))
    void api.get<{methods:string[];instructions:string}>('/me/orders/payment-config')
      .then(p=>{setMethods(p.methods);setInstructions(p.instructions)}).catch(()=>{})
    const token=new URLSearchParams(window.location.search).get('claim') ||
      sessionStorage.getItem('tapost:pending-order-claim')
    if(token&&/^[A-Za-z0-9_-]{43}$/.test(token)){
      setSecret(token);sessionStorage.removeItem('tapost:pending-order-claim')
      window.history.replaceState(null,'','/dashboard/orders')
    }
  },[reload])
  async function run(action:()=>Promise<void>){
    setBusy(true);setError('');setMessage('')
    try{await action();await reload()}catch(e){setError(e instanceof ApiError?e.message:'Unable to complete operation.')}
    finally{setBusy(false)}
  }
  async function choose(id:string){
    await run(async()=>setSelected(await api.get<OrderDetail>('/me/orders/'+id)))
  }
  async function pay(e:FormEvent){
    e.preventDefault();if(!selected)return
    const id=selected.order.id, amount=selected.order.totalCentavos
    if(amount==null)return
    await run(async()=>{
      const body={method,reference:paymentReference,amountCentavos:amount,idempotencyKey:crypto.randomUUID()}
      if(proof){
        const csrf=await csrfToken()
        const fd=new FormData()
        fd.append('payment',new Blob([JSON.stringify(body)],{type:'application/json'}))
        fd.append('proof',proof)
        const response=await fetch('/api/v1/me/orders/'+id+'/payment',{
          method:'POST',credentials:'same-origin',headers:{[csrf.headerName]:csrf.token},body:fd})
        if(!response.ok){
          const data=await response.json().catch(()=>({})) as {message?:string}
          throw new Error(data.message||'Payment submission could not be saved.')
        }
      }else await api.post('/me/orders/'+id+'/payment',body)
      setSelected(await api.get<OrderDetail>('/me/orders/'+id))
      setMessage('Payment claim submitted. StraightUp will verify actual funds independently.')
    })
  }
  return <Frame title="My orders" admin={false} subtitle="Access only orders you explicitly link using a private verification email.">
    <Feedback error={error} message={message}/>
    <div className="mt-6 grid gap-5 lg:grid-cols-[1fr_1.4fr]">
      <div className="space-y-5">
        <Panel title="Link an earlier guest inquiry">
          <p className="mb-4 text-xs leading-6 text-neutral-600">A matching email alone does not grant access. Enter the reference from your inquiry and follow the private email.</p>
          <form className="flex flex-wrap gap-3" onSubmit={e=>{e.preventDefault();void run(async()=>{
            const result=await api.post<{message:string}>('/me/orders/claim-request',{reference})
            setMessage(result.message)
          })}}>
            <input className="form-field flex-1" placeholder="TP-… order reference" required value={reference} onChange={e=>setReference(e.target.value)}/>
            <Btn type="submit" primary disabled={busy}>Send linking email</Btn>
          </form>
          {secret&&<div className="mt-5 border-t pt-5">
            <p className="mb-3 text-xs text-neutral-600">A private order-link token was provided. Confirm to attach it to this verified account.</p>
            <Btn primary disabled={busy} onClick={()=>void run(async()=>{
              await api.post('/me/orders/claim',{token:secret})
              setSecret('');setMessage('Order successfully linked.')
            })}>Confirm order ownership</Btn>
          </div>}
        </Panel>
        <Panel title="Linked orders">
          {rows.map(r=><button type="button" key={r.id} onClick={()=>void choose(r.id)}
            className="w-full border-t border-neutral-200 py-4 text-left hover:bg-neutral-50">
            <div className="flex flex-wrap justify-between gap-3"><strong className="text-sm">{r.reference}</strong>
              <State value={r.fulfillmentStatus}/></div>
            <p className="mt-2 text-sm">{r.quantity} × {r.productCode} · {peso(r.totalCentavos)}</p>
            <p className="mt-1 text-xs text-neutral-500">Payment: {pretty(r.paymentStatus)}</p>
          </button>)}
          {!rows.length&&<p className="text-sm text-neutral-500">No linked orders yet. Use your original reference to request secure linking.</p>}
        </Panel>
      </div>
      <div className="space-y-5">
        {selected?<><Panel title={'Order '+selected.order.reference}>
          <dl className="grid gap-4 text-sm sm:grid-cols-2">
            {[['Product',selected.order.productCode],['Quantity',String(selected.order.quantity)],
              ['Payment',pretty(selected.order.paymentStatus)],['Fulfillment',pretty(selected.order.fulfillmentStatus)],
              ['Approved quotation',peso(selected.order.totalCentavos)],
              ['Delivery',selected.order.deliveryDetails]].map(([k,v])=><div key={k}>
                <dt className="text-xs font-semibold uppercase tracking-wide text-neutral-500">{k}</dt><dd className="mt-1">{v}</dd>
              </div>)}
          </dl>
          {selected.shipment&&<p className="mt-5 border-t pt-4 text-sm">Shipped via {selected.shipment.courier} · {selected.shipment.reference}
            {selected.shipment.trackingUrl&&<a href={selected.shipment.trackingUrl} className="ml-2 font-semibold underline" target="_blank" rel="noopener noreferrer">Track</a>}
            {selected.shipment.deliveredAt&&<span className="block mt-2">Delivered {new Date(selected.shipment.deliveredAt).toLocaleDateString()}</span>}
          </p>}
        </Panel>
        <Panel title="Payment information">
          <p className="whitespace-pre-line text-sm leading-7 text-neutral-700">{instructions||'Contact StraightUp for verified payment instructions.'}</p>
          {selected.payments.map(p=><p className="mt-3 rounded-lg bg-neutral-50 p-3 text-sm" key={p.id}>
            {p.method} · {p.reference} — <strong>{pretty(p.reviewStatus)}</strong></p>)}
          {selected.order.fulfillmentStatus==='AWAITING_PAYMENT'&&
            ['UNPAID','REJECTED'].includes(selected.order.paymentStatus)&&<form className="mt-5 space-y-4" onSubmit={e=>void pay(e)}>
              <label className="block text-sm font-semibold">Approved payment method
                <select className="form-field mt-2" value={method} required onChange={e=>setMethod(e.target.value)}>
                  <option value="">Select a method</option>{methods.map(m=><option value={m} key={m}>{pretty(m)}</option>)}
                </select>
              </label>
              <Field label="Transaction/reference number" value={paymentReference} set={setPaymentReference} required/>
              <label className="block text-sm font-semibold">Optional private JPEG/PNG receipt (max 5 MB)
                <input className="mt-2 block w-full text-sm" type="file" accept="image/jpeg,image/png"
                  onChange={e=>setProof(e.target.files?.[0]||null)}/>
              </label>
              <p className="text-xs text-neutral-500">Your claim will remain PENDING_CONFIRMATION until an administrator independently verifies funds.</p>
              <Btn primary type="submit" disabled={busy||!method}>Submit payment claim for {peso(selected.order.totalCentavos)}</Btn>
            </form>}
        </Panel>
        <Panel title="Fulfillment timeline"><Trail events={selected.events}/></Panel>
        </>:<Panel title="Choose an order"><p className="text-sm text-neutral-500">Select a linked order to view its quotation, payment and delivery status.</p></Panel>}
      </div>
    </div>
  </Frame>
}

/** The one-time claim secret travels in a URL fragment, never an HTTP query. */
export function OrderClaimLandingPage(){
  const {account,loading}=useAuth()
  const navigate=useNavigate()
  useEffect(()=>{
    const secret=window.location.hash.slice(1)
    if(/^[A-Za-z0-9_-]{43}$/.test(secret)){
      sessionStorage.setItem('tapost:pending-order-claim',secret)
    }
    window.history.replaceState(null,'','/claim-order')
    if(account?.role==='CUSTOMER' && !loading) navigate('/dashboard/orders',{replace:true})
  },[account?.role,loading,navigate])
  return <SiteLayout><main className="container-pad flex min-h-[60vh] items-center justify-center py-16">
    <section className="w-full max-w-xl rounded-3xl border border-neutral-200 p-8">
      <p className="text-xs font-bold uppercase tracking-widest text-neutral-500">Private StraightUp order link</p>
      <h1 className="mt-3 text-3xl font-semibold">Confirm your order securely</h1>
      <p className="mt-4 text-sm leading-7 text-neutral-600">Sign in with the verified account that received this link, then explicitly confirm ownership. The claim secret is held only in this browser tab.</p>
      <div className="mt-6 flex flex-wrap gap-3">
        <Link to="/login" className="btn-primary">Sign in</Link>
        <Link to="/dashboard/orders" className="btn-outline">Review my order link</Link>
      </div>
    </section>
  </main></SiteLayout>
}
