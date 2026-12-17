import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { SectionIntro, SiteLayout } from '../components/SiteLayout'
import { api, ApiError } from '../lib/api'
import type { OrderInput, Receipt } from '../lib/api'

const initial: OrderInput = {
  customerName: '', email: '', contactNumber: '', productCode: 'TAPOST_STANDARD',
  quantity: 1, customizationPreferences: '', businessName: '',
  deliveryDetails: '', additionalMessage: '', privacyAccepted: false,
}
export function OrderPage() {
  const [form,setForm]=useState<OrderInput>(initial)
  const [artwork,setArtwork]=useState<File | undefined>()
  const [key,setKey]=useState(()=>crypto.randomUUID())
  const [receipt,setReceipt]=useState<Receipt | null>(null)
  const [error,setError]=useState('')
  const [fieldErrors,setFieldErrors]=useState<Record<string,string>>({})
  const [busy,setBusy]=useState(false)
  function update<K extends keyof OrderInput>(field:K,value:OrderInput[K]) {
    setForm(prev=>({...prev,[field]:value}))
    setKey(crypto.randomUUID())
    setFieldErrors({})
  }
  function changeArtwork(file?:File) {
    if(file && (!['image/jpeg','image/png'].includes(file.type) || file.size>5*1024*1024)) {
      setError('Artwork must be a JPEG or PNG under 5 MB.');return
    }
    setError('');setArtwork(file);setKey(crypto.randomUUID())
  }
  async function submit(e:FormEvent) {
    e.preventDefault()
    if(!form.privacyAccepted){setError('Please acknowledge the privacy notice.');return}
    setBusy(true);setError('');setFieldErrors({})
    try {
      const created=await api.post<Receipt>('/orders',form,{idempotencyKey:key,artwork})
      setReceipt(created)
    } catch(err) {
      if(err instanceof ApiError) {setError(err.message);setFieldErrors(err.fieldErrors)}
      else setError('Unable to send this inquiry. Please retry.')
    } finally {setBusy(false)}
  }
  if(receipt) return <SiteLayout><div className="container-pad flex min-h-[65vh] items-center justify-center py-16">
    <div className="w-full max-w-xl rounded-[26px] border border-neutral-200 p-8 text-center sm:p-12" role="status">
      <span className="mx-auto flex h-16 w-16 items-center justify-center rounded-full bg-neutral-950 text-2xl text-white" aria-hidden>✓</span>
      <h1 className="mt-7 text-3xl font-semibold tracking-tight">Inquiry received.</h1>
      <p className="mt-4 text-sm leading-7 text-neutral-600">StraightUp has received your request for review. It is not a confirmed purchase or payment.</p>
      <div className="mt-7 rounded-2xl bg-neutral-100 px-7 py-6"><p className="text-xs uppercase tracking-widest text-neutral-500">Your reference number</p>
        <p className="mt-2 break-all text-2xl font-bold">{receipt.reference}</p>
        <p className="mt-2 text-sm text-neutral-500">{receipt.fulfillmentStatus} · {receipt.paymentStatus}</p></div>
      <p className="mt-6 text-sm text-neutral-600">Keep this reference for future support conversations.</p>
      <div className="mt-8"><Link className="btn-primary" to="/">Return home</Link></div>
    </div>
  </div></SiteLayout>
  const label=(id:string,title:string,required=true)=> <label className="form-label" htmlFor={id}>{title}{required?' *':''}</label>
  const fieldError=(name:string)=> fieldErrors[name]?<p className="form-error" role="alert">{fieldErrors[name]}</p>:null
  return <SiteLayout><div className="container-pad max-w-5xl py-16 sm:py-24">
    <SectionIntro eyebrow="Request a quote" title="Let's create your StraightUp card.">Tell us what you need. We’ll review your inquiry before confirming customization, pricing, availability and payment instructions.</SectionIntro>
    <div className="mt-10 rounded-[26px] border border-neutral-200 p-6 sm:p-10">
      {error&&<div role="alert" className="mb-7 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{error}</div>}
      <form onSubmit={submit} className="space-y-10">
        <section><h2 className="mb-6 border-b border-neutral-200 pb-4 text-lg font-semibold">Contact information</h2>
          <div className="grid gap-5 sm:grid-cols-2">
            <div>{label('order-name','Full name')}<input className="form-field" id="order-name" autoComplete="name" required maxLength={120} value={form.customerName} onChange={e=>update('customerName',e.target.value)}/>{fieldError('customerName')}</div>
            <div>{label('order-email','Email address')}<input className="form-field" id="order-email" type="email" autoComplete="email" required maxLength={320} value={form.email} onChange={e=>update('email',e.target.value)}/>{fieldError('email')}</div>
            <div>{label('order-phone','Contact number')}<input className="form-field" id="order-phone" type="tel" autoComplete="tel" required minLength={7} maxLength={35} value={form.contactNumber} onChange={e=>update('contactNumber',e.target.value)}/>{fieldError('contactNumber')}</div>
            <div>{label('order-business','Business name',false)}<input className="form-field" id="order-business" maxLength={140} value={form.businessName} onChange={e=>update('businessName',e.target.value)}/></div>
          </div>
        </section>
        <section><h2 className="mb-6 border-b border-neutral-200 pb-4 text-lg font-semibold">Card details</h2>
          <div className="grid gap-5 sm:grid-cols-2">
            <div>{label('order-product','Product')}<select className="form-field" id="order-product" value={form.productCode} onChange={e=>update('productCode',e.target.value)}><option value="TAPOST_STANDARD">StraightUp Standard NFC Card — Request a Quote</option></select></div>
            <div>{label('order-qty','Quantity')}<input className="form-field" id="order-qty" type="number" min={1} max={100} required value={form.quantity} onChange={e=>update('quantity',Number(e.target.value))}/>{fieldError('quantity')}</div>
            <div className="sm:col-span-2">{label('order-custom','Customization preferences')}<textarea className="form-field min-h-28" id="order-custom" required maxLength={1000} value={form.customizationPreferences} onChange={e=>update('customizationPreferences',e.target.value)} placeholder="Card finish, printed name, logo placement, or other preferences"/>{fieldError('customizationPreferences')}</div>
            <div className="sm:col-span-2">{label('order-delivery','Delivery location/details')}<textarea className="form-field min-h-24" id="order-delivery" required maxLength={500} value={form.deliveryDetails} onChange={e=>update('deliveryDetails',e.target.value)} placeholder="City/municipality, province and preferred fulfillment details"/>{fieldError('deliveryDetails')}</div>
            <div className="sm:col-span-2">{label('order-artwork','Reference artwork',false)}<input className="form-field" id="order-artwork" type="file" accept=".png,.jpg,.jpeg,image/png,image/jpeg"
              onChange={e=>changeArtwork(e.target.files?.[0])}/><p className="form-help">Optional JPEG or PNG under 5 MB. Uploaded privately, stripped of metadata and visible only to StraightUp administrators. WebP is not supported.</p></div>
            <div className="sm:col-span-2">{label('order-message','Additional message',false)}<textarea className="form-field min-h-24" id="order-message" maxLength={1500} value={form.additionalMessage} onChange={e=>update('additionalMessage',e.target.value)}/></div>
          </div>
        </section>
        <section className="rounded-2xl bg-neutral-100 p-5">
          <label className="flex items-start gap-3 text-sm leading-7 text-neutral-700">
            <input className="mt-1 h-5 w-5 shrink-0 accent-black" type="checkbox" required checked={form.privacyAccepted} onChange={e=>update('privacyAccepted',e.target.checked)}/>
            <span>I have read the <Link className="font-semibold underline" to="/privacy">draft privacy notice</Link> and acknowledge that my inquiry information will be used to contact me about my request. This is not an order or payment confirmation.</span>
          </label>
        </section>
        <div className="flex flex-wrap items-center justify-between gap-5"><p className="text-xs text-neutral-500">Required fields marked *. Submit once; safe retries use the same request key.</p><button type="submit" disabled={busy} className="btn-primary">{busy?'Submitting…':'Submit order inquiry ↗'}</button></div>
      </form>
    </div>
  </div></SiteLayout>
}
