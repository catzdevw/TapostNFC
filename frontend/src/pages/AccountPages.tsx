import { useEffect, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { SiteLayout } from '../components/SiteLayout'
import { api, ApiError, clearCsrf } from '../lib/api'
import type { Account, AdminOrder, Page } from '../lib/api'
import { ProfileSummary } from './ProfilePages'

function AuthFrame({ title, subtitle, children }: { title:string; subtitle:string; children:ReactNode }) {
  return <SiteLayout><div className="container-pad flex min-h-[65vh] items-start justify-center py-16">
    <div className="w-full max-w-lg rounded-[26px] border border-neutral-200 bg-white p-6 shadow-sm sm:p-10">
      <h1 className="text-3xl font-semibold tracking-[-.05em]">{title}</h1>
      <p className="mt-3 text-sm leading-7 text-neutral-600">{subtitle}</p>
      <div className="mt-8">{children}</div>
    </div>
  </div></SiteLayout>
}
function Feedback({ error, message }: { error?: string; message?: string }) {
  return <>
    {error && <div role="alert" className="mb-5 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{error}</div>}
    {message && <div role="status" className="mb-5 rounded-xl border border-neutral-200 bg-neutral-50 p-4 text-sm text-neutral-700">{message}</div>}
  </>
}
function Field({ id, label, type='text', value, onChange, autoComplete, minLength, maxLength, required=true }:{
  id:string;label:string;type?:string;value:string;onChange:(s:string)=>void;
  autoComplete?:string;minLength?:number;maxLength?:number;required?:boolean
}) {
  return <div><label className="form-label" htmlFor={id}>{label}</label>
    <input className="form-field" id={id} type={type} value={value}
      onChange={e=>onChange(e.target.value)} autoComplete={autoComplete}
      minLength={minLength} maxLength={maxLength} required={required}/></div>
}
function useSubmission() {
  const [pending,setPending]=useState(false)
  const [error,setError]=useState('')
  const [message,setMessage]=useState('')
  const run=async (action:()=>Promise<void>)=>{
    setPending(true);setError('');setMessage('')
    try{await action()}
    catch(err){setError(err instanceof ApiError?err.message:'Unable to complete this request.')}
    finally{setPending(false)}
  }
  return {pending,error,message,setMessage,run}
}

export function RegisterPage() {
  const [name,setName]=useState('');const [email,setEmail]=useState('')
  const [password,setPassword]=useState('');const [confirm,setConfirm]=useState('')
  const [accepted,setAccepted]=useState(false);const state=useSubmission()
  async function submit(e:FormEvent) {
    e.preventDefault()
    if(password!==confirm){state.setMessage('');return state.run(async()=>{throw new ApiError(400,'MISMATCH','Passwords do not match.')})}
    await state.run(async()=>{
      const reply=await api.post<{message:string}>('/auth/register',{displayName:name,email,password,acceptsTerms:accepted})
      state.setMessage(reply.message)
      setPassword('');setConfirm('')
    })
  }
  return <AuthFrame title="Create your StraightUp account" subtitle="Manage your future card and digital profile from one secure place.">
    <Feedback error={state.error} message={state.message}/>
    <form onSubmit={submit} className="space-y-5">
      <Field id="register-name" label="Display name" value={name} onChange={setName} maxLength={120} autoComplete="name"/>
      <Field id="register-email" label="Email address" type="email" value={email} onChange={setEmail} maxLength={320} autoComplete="email"/>
      <Field id="register-password" label="Password" type="password" value={password} onChange={setPassword} minLength={12} maxLength={128} autoComplete="new-password"/>
      <Field id="register-confirm" label="Confirm password" type="password" value={confirm} onChange={setConfirm} minLength={12} maxLength={128} autoComplete="new-password"/>
      <label className="flex cursor-pointer items-start gap-3 text-sm leading-6 text-neutral-600">
        <input className="mt-1 h-4 w-4 accent-neutral-950" type="checkbox" checked={accepted} onChange={e=>setAccepted(e.target.checked)} required/>
        <span>I acknowledge the <Link className="underline" to="/terms">draft terms</Link> and <Link className="underline" to="/privacy">privacy notice</Link>.</span>
      </label>
      <button className="btn-primary w-full" disabled={state.pending}>{state.pending?'Creating account…':'Create account'}</button>
    </form><p className="mt-6 text-center text-sm text-neutral-600">Already registered? <Link className="font-semibold text-black underline" to="/login">Sign in</Link></p>
  </AuthFrame>
}

export function LoginPage({ admin=false }: { admin?:boolean }) {
  const [email,setEmail]=useState('');const [password,setPassword]=useState('')
  const state=useSubmission();const navigate=useNavigate();const auth=useAuth()
  async function submit(e:FormEvent) {
    e.preventDefault()
    await state.run(async()=>{
      const user=await api.post<Account>('/auth/login',{email,password,portal:admin?'admin':'customer'})
      clearCsrf();await auth.refresh()
      // Invitation remains tab-scoped during sign-in; return to explicit confirmation.
      const pending=typeof sessionStorage!=='undefined' && !!sessionStorage.getItem('tapost:pending-activation')
      const pendingOrder=typeof sessionStorage!=='undefined' && !!sessionStorage.getItem('tapost:pending-order-claim')
      navigate(user.role==='ADMIN'?'/admin':pending?'/activate':pendingOrder?'/dashboard/orders':'/dashboard',{replace:true})
    })
  }
  return <AuthFrame title={admin?'Administrator sign in':'Welcome back'} subtitle={admin?'Access to StraightUp operations is restricted to authorized administrators.':'Sign in to your secure customer account.'}>
    <Feedback error={state.error}/>
    <form onSubmit={submit} className="space-y-5">
      <Field id="login-email" label="Email address" type="email" value={email} onChange={setEmail} autoComplete="username"/>
      <Field id="login-password" label="Password" type="password" value={password} onChange={setPassword} autoComplete="current-password"/>
      <div className="text-right"><Link to="/forgot-password" className="text-sm font-medium underline">Forgot password?</Link></div>
      <button disabled={state.pending} className="btn-primary w-full">{state.pending?'Signing in…':'Sign in'}</button>
    </form>
    {!admin && <p className="mt-6 text-center text-sm text-neutral-600">New to StraightUp? <Link className="font-semibold text-black underline" to="/register">Create an account</Link></p>}
  </AuthFrame>
}

function tokenFromLocation() {
  const token=new URLSearchParams(window.location.search).get('token') ?? ''
  return token.length<=256?token:''
}
function usePrivateToken() {
  const [token]=useState(tokenFromLocation)
  useEffect(()=>{
    if(window.location.search.includes('token=')) window.history.replaceState({},'',window.location.pathname)
  },[])
  return token
}
export function VerifyEmailPage() {
  const token=usePrivateToken();const state=useSubmission()
  const [email,setEmail]=useState('')
  async function submit(e:FormEvent) {
    e.preventDefault()
    await state.run(async()=>{
      const reply=await api.post<{message:string}>('/auth/verify-email',{token})
      state.setMessage(reply.message)
    })
  }
  async function resend(e:FormEvent) {
    e.preventDefault()
    await state.run(async()=>{
      const reply=await api.post<{message:string}>('/auth/verification/resend',{email})
      state.setMessage(reply.message)
    })
  }
  return <AuthFrame title="Verify your email" subtitle="Verification links are single-use and expire for your security.">
    <Feedback error={state.error} message={state.message}/>
    {token?<form onSubmit={submit}><p className="mb-5 text-sm leading-7 text-neutral-600">Select the button below to complete verification. Opening an email link does not automatically consume it.</p>
      <button className="btn-primary w-full" disabled={state.pending}>{state.pending?'Verifying…':'Verify my email'}</button></form>
    :<form onSubmit={resend} className="space-y-5"><Field id="resend-email" label="Account email" type="email" value={email} onChange={setEmail}/>
      <button className="btn-primary w-full" disabled={state.pending}>{state.pending?'Sending…':'Resend verification link'}</button></form>}
    <p className="mt-6 text-center text-sm"><Link to="/login" className="underline">Return to sign in</Link></p>
  </AuthFrame>
}

export function ForgotPasswordPage() {
  const [email,setEmail]=useState('');const state=useSubmission()
  async function submit(e:FormEvent) {
    e.preventDefault()
    await state.run(async()=>{const reply=await api.post<{message:string}>('/auth/password/forgot',{email});state.setMessage(reply.message)})
  }
  return <AuthFrame title="Reset your password" subtitle="Enter your account email and we will send instructions if the address is eligible.">
    <Feedback error={state.error} message={state.message}/>
    <form onSubmit={submit} className="space-y-5"><Field id="forgot-email" label="Email address" type="email" value={email} onChange={setEmail}/>
      <button className="btn-primary w-full" disabled={state.pending}>{state.pending?'Sending…':'Send reset instructions'}</button></form>
    <p className="mt-6 text-center text-sm"><Link to="/login" className="underline">Back to login</Link></p>
  </AuthFrame>
}
export function ResetPasswordPage() {
  const token=usePrivateToken();const state=useSubmission()
  const [password,setPassword]=useState('');const [confirm,setConfirm]=useState('')
  async function submit(e:FormEvent) {
    e.preventDefault()
    await state.run(async()=>{
      if(password!==confirm) throw new ApiError(400,'MISMATCH','Passwords do not match.')
      const reply=await api.post<{message:string}>('/auth/password/reset',{token,newPassword:password})
      state.setMessage(reply.message);setPassword('');setConfirm('')
    })
  }
  return <AuthFrame title="Choose a new password" subtitle="Use a unique password of at least 12 characters. A reset link is valid once.">
    <Feedback error={state.error} message={state.message}/>
    {token?<form onSubmit={submit} className="space-y-5">
      <Field id="reset-password" label="New password" type="password" value={password} onChange={setPassword} minLength={12} maxLength={128} autoComplete="new-password"/>
      <Field id="reset-confirm" label="Confirm new password" type="password" value={confirm} onChange={setConfirm} minLength={12} maxLength={128} autoComplete="new-password"/>
      <button className="btn-primary w-full" disabled={state.pending}>{state.pending?'Resetting…':'Save new password'}</button></form>
      :<p className="text-sm text-neutral-600">This page needs a valid reset link. <Link className="underline" to="/forgot-password">Request a new one</Link>.</p>}
    <p className="mt-6 text-center text-sm"><Link to="/login" className="underline">Back to login</Link></p>
  </AuthFrame>
}

export function ProtectedRoute({role,children}: {role:'CUSTOMER'|'ADMIN';children:ReactNode}) {
  const {account,loading}=useAuth()
  if(loading) return <SiteLayout><div role="status" className="container-pad py-24 text-neutral-600">Checking your session…</div></SiteLayout>
  if(!account) return <Navigate to={role==='ADMIN'?'/admin/login':'/login'} replace/>
  if(role==='ADMIN' && account.role!=='ADMIN') return <Navigate to="/dashboard" replace/>
  if(role==='CUSTOMER' && account.role==='ADMIN') return <Navigate to="/admin" replace/>
  return <>{children}</>
}
export function CustomerDashboard() {
  const {account,signOut}=useAuth()
  const [error,setError]=useState('');const [message,setMessage]=useState('')
  const [sending,setSending]=useState(false)
  const navigate=useNavigate()
  if(!account) return null
  async function logout() {
    try{await signOut();navigate('/',{replace:true})}
    catch{setError('Unable to sign out. Please try again.')}
  }
  async function resend() {
    setSending(true);setError('');setMessage('')
    try{const reply=await api.post<{message:string}>('/auth/verification/resend',{email:account!.email});setMessage(reply.message)}
    catch(err){setError(err instanceof ApiError?err.message:'Unable to send email.')}
    finally{setSending(false)}
  }
  return <SiteLayout><div className="container-pad py-16 sm:py-24">
    <div className="flex flex-wrap items-center justify-between gap-5"><div><p className="text-xs font-bold uppercase tracking-widest text-neutral-500">Customer dashboard</p><h1 className="mt-4 text-4xl font-semibold tracking-[-.06em]">Welcome, {account.displayName}.</h1></div>
      <button className="btn-outline" onClick={logout}>Sign out</button></div>
    <Feedback error={error} message={message}/>
    <div className="mt-10 grid gap-6 lg:grid-cols-2">
      <section className="rounded-[24px] border border-neutral-200 p-7"><h2 className="text-xl font-semibold">Your account</h2>
        <dl className="mt-6 space-y-5 text-sm">
          <div><dt className="text-neutral-500">Name</dt><dd className="mt-1 font-semibold">{account.displayName}</dd></div>
          <div><dt className="text-neutral-500">Email</dt><dd className="mt-1 font-semibold">{account.email}</dd></div>
          <div><dt className="text-neutral-500">Email status</dt><dd className="mt-1 font-semibold">{account.emailVerified?'Verified':'Awaiting verification'}</dd></div>
          <div><dt className="text-neutral-500">Member since</dt><dd className="mt-1 font-semibold">{new Date(account.createdAt).toLocaleDateString()}</dd></div>
        </dl>
        {!account.emailVerified && <div className="mt-7 rounded-xl bg-neutral-100 p-4"><p className="mb-3 text-sm">Check your inbox to verify your email before future card activation.</p><button className="btn-outline" disabled={sending} onClick={resend}>{sending?'Sending…':'Resend verification email'}</button></div>}
      </section>
      <ProfileSummary/>
    </div>
    <div className="mt-7 rounded-3xl border border-neutral-200 p-7">
      <h2 className="text-xl font-semibold">My orders and payment tracking</h2>
      <p className="mt-3 text-sm leading-7 text-neutral-600">Securely link guest inquiries, view quotation and payment statuses, and track shipping and delivery.</p>
      <Link to="/dashboard/orders" className="btn-primary mt-5">My orders →</Link>
    </div>
    <div className="mt-7 rounded-3xl border border-neutral-200 p-7">
      <h2 className="text-xl font-semibold">Your NFC cards</h2>
      <p className="mt-3 text-sm leading-7 text-neutral-600">View activated cards, manage public links and report a lost card. Only email-bound invitations can activate ownership.</p>
      <Link to="/dashboard/cards" className="btn-primary mt-5">Manage my cards ↗</Link>
    </div>
  </div></SiteLayout>
}

export function AdminDashboard() {
  const {account,signOut}=useAuth()
  const navigate=useNavigate()
  const [orders,setOrders]=useState<Page<AdminOrder>|null>(null)
  const [page,setPage]=useState(0)
  const [error,setError]=useState('')
  const [busy,setBusy]=useState(true)
  useEffect(()=>{
    let cancelled=false
    api.get<Page<AdminOrder>>('/admin/orders?page='+page+'&size=20')
      .then(data=>{if(!cancelled){setOrders(data);setBusy(false)}})
      .catch(err=>{if(!cancelled){setError(err instanceof ApiError?err.message:'Unable to load inquiries.');setBusy(false)}})
    return ()=>{cancelled=true}
  },[page])
  async function logout(){try{await signOut();navigate('/',{replace:true})}catch{setError('Unable to sign out.')}}
  return <SiteLayout><div className="container-pad py-16">
    <div className="flex flex-wrap justify-between gap-6"><div><p className="text-xs font-bold uppercase tracking-widest text-neutral-500">Restricted operations</p>
      <h1 className="mt-4 text-4xl font-semibold tracking-[-.06em]">StraightUp Administration</h1><p className="mt-3 text-sm text-neutral-600">Signed in as {account?.displayName} ({account?.email})</p></div>
      <button className="btn-outline" onClick={logout}>Sign out</button></div>
    <div className="mt-10 grid gap-4 sm:grid-cols-3">
      <Link to="/admin/cards" className="rounded-2xl border border-neutral-200 p-5 text-sm font-semibold hover:bg-neutral-50">NFC card provisioning and QA ↗</Link>
      <div className="rounded-2xl border border-neutral-200 p-5 text-sm font-medium">Order inquiries · read only</div>
      <div className="rounded-2xl border border-neutral-200 p-5 text-sm font-medium">Payments and fulfillment · upcoming</div>
    </div>
    <section className="mt-10"><h2 className="text-2xl font-semibold">Incoming inquiries</h2>
      <p className="mt-2 text-sm text-neutral-500">Customer information is private. This view is restricted to administrators.</p>
      <Feedback error={error}/>
      {busy ? <p className="mt-8" role="status">Loading inquiries…</p> :
      orders?.content.length ? <div className="mt-6 overflow-x-auto rounded-2xl border border-neutral-200">
        <table className="min-w-[850px] w-full text-left text-sm"><thead className="bg-neutral-100 text-xs uppercase tracking-wide text-neutral-600">
          <tr>{['Reference','Customer','Product','Qty','Status','Artwork','Submitted'].map(h=><th key={h} scope="col" className="px-5 py-4">{h}</th>)}</tr></thead>
          <tbody className="divide-y divide-neutral-200">{orders.content.map(order=><tr key={order.reference}>
            <td className="px-5 py-4 font-semibold">{order.reference}</td><td className="px-5 py-4">{order.customerName}<div className="text-neutral-500">{order.email}</div></td>
            <td className="px-5 py-4">{order.productCode}</td><td className="px-5 py-4">{order.quantity}</td>
            <td className="px-5 py-4">{order.fulfillmentStatus}<div className="text-neutral-500">{order.paymentStatus}</div></td>
            <td className="px-5 py-4">{order.hasArtwork ? <a href={"/api/v1/admin/orders/" + order.id + "/artwork"} target="_blank" rel="noopener noreferrer" className="font-medium underline">View image</a> : <span className="text-neutral-400">None</span>}</td>
            <td className="px-5 py-4">{new Date(order.createdAt).toLocaleDateString()}</td>
          </tr>)}</tbody></table></div>
        : <div className="mt-6 rounded-2xl border border-neutral-200 p-8 text-sm text-neutral-600">No inquiries have been received yet.</div>}
      <div className="mt-6 flex items-center gap-4">
        <button className="btn-outline" disabled={page===0} onClick={()=>{setBusy(true);setPage(p=>p-1)}}>Previous</button>
        <span className="text-sm" aria-live="polite">Page {page+1} of {Math.max(orders?.totalPages??1,1)}</span>
        <button className="btn-outline" disabled={!orders || page>=orders.totalPages-1} onClick={()=>{setBusy(true);setPage(p=>p+1)}}>Next</button>
      </div>
    </section>
  </div></SiteLayout>
}
