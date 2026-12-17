import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { SiteLayout } from '../components/SiteLayout'
import { ProfileCard } from '../components/ProfileCard'
import { useAuth } from '../auth/AuthContext'
import { api, ApiError } from '../lib/api'
import type { LinkType, PrivateProfile, ProfileEdit, ProfileLinkInput, PublicProfile } from './ProfileTypes'
import { editFromProfile, startingProfile } from './ProfileTypes'

function Alert({text,warning=false}:{text:string;warning?:boolean}) {
  return <p role={warning?'alert':'status'} className={'rounded-xl p-4 text-sm leading-6 '+
    (warning?'border border-red-200 bg-red-50 text-red-800':'border border-neutral-200 bg-neutral-50 text-neutral-700')}>{text}</p>
}
function Field({id,label,value,onChange,maxLength=120,multiline=false,type='text',help}:{id:string;label:string;
  value:string;onChange:(v:string)=>void;maxLength?:number;multiline?:boolean;type?:string;help?:string}) {
  return <div><label htmlFor={id} className="form-label">{label}</label>
    {multiline?<textarea id={id} value={value} onChange={e=>onChange(e.target.value)}
      maxLength={maxLength} rows={4} className="form-field" />:
      <input id={id} value={value} onChange={e=>onChange(e.target.value)} type={type}
        maxLength={maxLength} className="form-field"/>}
    {help&&<p className="form-help">{help}</p>}</div>
}
function Toggle({id,checked,onChange,children}:{id:string;checked:boolean;onChange:(v:boolean)=>void;children:React.ReactNode}) {
  return <label htmlFor={id} className="mt-2 flex cursor-pointer items-center gap-3 text-xs text-neutral-600">
    <input id={id} className="h-4 w-4 accent-black" type="checkbox" checked={checked}
      onChange={e=>onChange(e.target.checked)}/>{children}</label>
}
export function ProfileEditor() {
  const {account}=useAuth()
  const [form,setForm]=useState<ProfileEdit>(()=>startingProfile(account?.displayName||''))
  const [profile,setProfile]=useState<PrivateProfile|null>(null)
  const [loading,setLoading]=useState(true)
  const [busy,setBusy]=useState(false)
  const [dirty,setDirty]=useState(false)
  const [error,setError]=useState('')
  const [message,setMessage]=useState('')
  const [imageVersion,setImageVersion]=useState(0)

  useEffect(()=>{
    let active=true
    api.get<PrivateProfile>('/me/profile').then(p=>{if(active){setProfile(p);setForm(editFromProfile(p))}})
      .catch(e=>{
        if(active && (!(e instanceof ApiError) || e.status!==404))setError('Unable to load your profile. Please refresh.')
      }).finally(()=>{if(active)setLoading(false)})
    return()=>{active=false}
  },[])
  function change<K extends keyof ProfileEdit>(key:K,value:ProfileEdit[K]) {
    setForm(old=>({...old,[key]:value}));setDirty(true);setMessage('')
  }
  function setLink(i:number,changes:Partial<ProfileLinkInput>){
    change('links',form.links.map((link,index)=>index===i?{...link,...changes}:link))
  }
  function moveLink(i:number,delta:number) {
    const target=i+delta
    if(target<0||target>=form.links.length)return
    const next=[...form.links];[next[i],next[target]]=[next[target],next[i]]
    change('links',next)
  }
  async function save(e?:FormEvent) {
    e?.preventDefault();setBusy(true);setError('');setMessage('')
    try {
      const latest=profile
        ?await api.patch<PrivateProfile>('/me/profile',form)
        :await api.post<PrivateProfile>('/me/profile',form)
      setProfile(latest);setForm(editFromProfile(latest));setDirty(false)
      setMessage('Profile saved. Preview your changes or publish when ready.')
    }catch(e){setError(e instanceof ApiError?e.message:'Unable to save your profile.')}
    finally{setBusy(false)}
  }
  async function statusChange(action:'publish'|'unpublish') {
    if(dirty){setError('Save your changes before changing publication status.');return}
    setBusy(true);setError('');setMessage('')
    try {
      const latest=await api.post<PrivateProfile>('/me/profile/'+action,{})
      setProfile(latest);setForm(editFromProfile(latest))
      setMessage(action==='publish'?'Your profile is public.':'Your profile is now private.')
    }catch(e){setError(e instanceof ApiError?e.message:'Unable to update publication status.')}
    finally{setBusy(false)}
  }
  async function upload(file:File | undefined) {
    if(!file)return
    if(!profile){setError('Save your profile before uploading a photo.');return}
    if(!['image/png','image/jpeg'].includes(file.type)||file.size>5*1024*1024){
      setError('Choose a PNG or JPEG smaller than 5 MB.');return
    }
    setBusy(true);setError('');setMessage('')
    try {
      const latest=await api.upload<PrivateProfile>('/me/profile/avatar',file)
      setProfile(latest);setImageVersion(v=>v+1);setMessage('Profile photo uploaded.')
    }catch(e){setError(e instanceof ApiError?e.message:'Unable to upload photo.')}
    finally{setBusy(false)}
  }
  async function removePhoto() {
    setBusy(true);setError('');setMessage('')
    try {
      await api.remove('/me/profile/avatar')
      const current=await api.get<PrivateProfile>('/me/profile')
      setProfile(current);setImageVersion(v=>v+1);setMessage('Photo removed.')
    }catch(e){setError(e instanceof ApiError?e.message:'Unable to remove photo.')}
    finally{setBusy(false)}
  }
  if(loading)return <SiteLayout><main className="container-pad py-20" role="status">Loading profile editor…</main></SiteLayout>
  const hasAction=(form.emailPublic&&!!form.contactEmail)||(form.phonePublic&&!!form.phoneNumber)||
    (form.websitePublic&&!!form.websiteUrl)||form.links.some(l=>l.isPublic)
  const complete=!!form.displayName.trim()&&!!form.professionalTitle.trim()&&form.titlePublic&&hasAction
  return <SiteLayout><main className="container-pad max-w-6xl py-12 sm:py-20">
    <div className="flex flex-wrap items-end justify-between gap-5">
      <div><p className="text-xs font-bold uppercase tracking-[.2em] text-neutral-500">Customer workspace / Digital identity</p>
        <h1 className="mt-3 text-4xl font-semibold tracking-[-.06em] sm:text-5xl">Edit your profile</h1>
        <p className="mt-3 text-sm leading-7 text-neutral-600">You control what visitors see. Your account login email is never made public automatically.</p></div>
      <div className="flex flex-wrap gap-2">
        <span className="rounded-full border border-neutral-300 px-4 py-2 text-xs font-semibold">{profile?.status||'NOT CREATED'}</span>
        <Link to="/dashboard" className="btn-outline">Dashboard</Link>
      </div>
    </div>
    <div className="mt-7 space-y-3" aria-live="polite">
      {error&&<Alert text={error} warning/>}{message&&<Alert text={message}/>}
      {profile?.status==='SUSPENDED'&&<Alert warning text="This profile is suspended. Contact StraightUp support to request restoration."/>}
      <div className="rounded-2xl border border-neutral-200 bg-neutral-50 p-5">
        <div className="flex items-center justify-between"><strong className="text-sm">Ready to publish</strong>
          <span className="text-sm font-semibold">{complete?'Core details complete':'Details needed'}</span></div>
        <p className="mt-2 text-xs leading-6 text-neutral-600">Required: display name, publicly visible professional title and at least one public contact action. You must also verify your account email.</p>
        {!account?.emailVerified&&<p className="mt-2 text-sm font-semibold">Email verification required before publication.</p>}
      </div>
    </div>
    <div className="mt-8 grid gap-8 lg:grid-cols-[1fr_300px]">
      <form id="profile-form" onSubmit={save} className="space-y-7">
        <section className="rounded-3xl border border-neutral-200 p-6 sm:p-8">
          <h2 className="text-xl font-semibold">Identity</h2><p className="mt-1 text-sm text-neutral-500">Displayed to visitors when published.</p>
          <div className="mt-6 grid gap-5 sm:grid-cols-2">
            <Field id="p-name" label="Display name *" value={form.displayName} onChange={v=>change('displayName',v)}/>
            <Field id="p-slug" label="Public URL slug *" value={form.slug} maxLength={64}
              onChange={v=>change('slug',v.toLowerCase())} help="Lowercase letters, numbers and hyphens; e.g. alex-morgan"/>
            <div><Field id="p-title" label="Professional title *" value={form.professionalTitle} onChange={v=>change('professionalTitle',v)}/>
              <Toggle id="v-title" checked={form.titlePublic} onChange={v=>change('titlePublic',v)}>Show title publicly</Toggle></div>
            <div><Field id="p-business" label="Business / organization" maxLength={140} value={form.businessName} onChange={v=>change('businessName',v)}/>
              <Toggle id="v-business" checked={form.businessPublic} onChange={v=>change('businessPublic',v)}>Show business publicly</Toggle></div>
            <div className="sm:col-span-2"><Field id="p-bio" label="Short biography" value={form.biography} maxLength={500} multiline onChange={v=>change('biography',v)}/>
              <Toggle id="v-bio" checked={form.biographyPublic} onChange={v=>change('biographyPublic',v)}>Show biography publicly</Toggle></div>
          </div>
        </section>
        <section className="rounded-3xl border border-neutral-200 p-6 sm:p-8">
          <h2 className="text-xl font-semibold">Profile photo</h2>
          <p className="mt-2 text-sm text-neutral-600">PNG or JPEG, maximum 5 MB. Images are re-encoded before storage. Save your profile first.</p>
          <div className="mt-5 flex flex-wrap items-center gap-5">
            <div className="flex h-20 w-20 items-center justify-center overflow-hidden rounded-2xl bg-neutral-200 text-2xl font-bold">
              {profile?.hasAvatar?<img key={imageVersion} src={'/api/v1/me/profile/avatar?v='+imageVersion} alt="Current profile avatar" className="h-full w-full object-cover"/>:
                <span>{form.displayName.trim().charAt(0).toUpperCase()||'T'}</span>}
            </div>
            <div className="flex-1">
              <label htmlFor="avatar-upload" className="form-label">Upload a profile photo</label>
              <input id="avatar-upload" type="file" accept="image/png,image/jpeg" className="block max-w-full text-sm"
                disabled={busy||!profile||profile.status==='SUSPENDED'} onChange={e=>{void upload(e.target.files?.[0]);e.target.value=''}}/>
              {profile?.hasAvatar&&<button type="button" onClick={removePhoto} disabled={busy||profile.status==='SUSPENDED'} className="mt-3 text-sm font-semibold underline">Remove photo</button>}
            </div>
          </div>
        </section>
        <section className="rounded-3xl border border-neutral-200 p-6 sm:p-8">
          <h2 className="text-xl font-semibold">Contact & visibility</h2>
          <p className="mt-2 text-sm text-neutral-500">Email, phone, website and address start private. Turn on a switch only to share that field.</p>
          <div className="mt-6 grid gap-5 sm:grid-cols-2">
            <div><Field id="p-email" label="Public contact email (not your login email)" type="email" maxLength={320} value={form.contactEmail} onChange={v=>change('contactEmail',v)}/>
              <Toggle id="v-email" checked={form.emailPublic} onChange={v=>change('emailPublic',v)}>Display contact email</Toggle></div>
            <div><Field id="p-phone" label="Phone number" maxLength={35} value={form.phoneNumber} onChange={v=>change('phoneNumber',v)}/>
              <Toggle id="v-phone" checked={form.phonePublic} onChange={v=>change('phonePublic',v)}>Display phone number</Toggle></div>
            <div><Field id="p-site" label="Website (https://…)" maxLength={500} value={form.websiteUrl} onChange={v=>change('websiteUrl',v)}/>
              <Toggle id="v-website" checked={form.websitePublic} onChange={v=>change('websitePublic',v)}>Display website</Toggle></div>
            <div><Field id="p-address" label="Address / city" maxLength={300} value={form.address} onChange={v=>change('address',v)}/>
              <Toggle id="v-address" checked={form.addressPublic} onChange={v=>change('addressPublic',v)}>Display address</Toggle></div>
          </div>
        </section>
        <section className="rounded-3xl border border-neutral-200 p-6 sm:p-8">
          <h2 className="text-xl font-semibold">Social & action links</h2>
          <p className="mt-2 text-sm text-neutral-600">Up to 20. Add, hide, move or remove links. Only visible links appear publicly.</p>
          <div className="mt-6 space-y-4">{form.links.map((link,i)=><div className="rounded-2xl border border-neutral-200 bg-neutral-50 p-5" key={i}>
            <div className="grid gap-3 sm:grid-cols-[130px_1fr]">
              <div><label className="form-label" htmlFor={'link-type-'+i}>Type</label><select id={'link-type-'+i} className="form-field" value={link.type}
                onChange={e=>setLink(i,{type:e.target.value as LinkType})}><option value="SOCIAL">Social</option><option value="WEBSITE">Website</option><option value="CUSTOM">Custom</option></select></div>
              <Field id={'link-label-'+i} label="Button label" value={link.label} maxLength={64} onChange={v=>setLink(i,{label:v})}/>
              <div className="sm:col-span-2"><Field id={'link-url-'+i} label="Link URL (http or https)" value={link.url} maxLength={500} onChange={v=>setLink(i,{url:v})}/></div>
            </div>
            <div className="mt-4 flex flex-wrap items-center justify-between gap-2">
              <Toggle id={'link-public-'+i} checked={link.isPublic} onChange={v=>setLink(i,{isPublic:v})}>Visible to visitors</Toggle>
              <div className="flex gap-2 text-xs font-semibold">
                <button type="button" disabled={i===0} onClick={()=>moveLink(i,-1)} className="rounded-lg border px-3 py-2 disabled:opacity-30" aria-label={'Move '+link.label+' up'}>↑</button>
                <button type="button" disabled={i===form.links.length-1} onClick={()=>moveLink(i,1)} className="rounded-lg border px-3 py-2 disabled:opacity-30" aria-label={'Move '+link.label+' down'}>↓</button>
                <button type="button" onClick={()=>change('links',form.links.filter((_,n)=>n!==i))} className="rounded-lg border px-3 py-2">Remove</button>
              </div>
            </div>
          </div>)}</div>
          <button type="button" disabled={form.links.length>=20} onClick={()=>change('links',[...form.links,{type:'SOCIAL',label:'',url:'https://',isPublic:false}])}
            className="btn-outline mt-5">+ Add a link</button>
        </section>
        <div className="sticky bottom-3 z-10 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-neutral-200 bg-white/95 p-4 shadow-lg backdrop-blur">
          <p className="text-xs text-neutral-500">{dirty?'Unsaved changes':'Changes saved'}</p>
          <div className="flex flex-wrap gap-2"><button disabled={busy||profile?.status==='SUSPENDED'} type="submit" className="btn-primary">
            {busy?'Working…':profile?'Save changes':'Create profile'}</button>
            {profile&&<Link to="/dashboard/profile/preview" className="btn-outline">Preview saved profile</Link>}</div>
        </div>
      </form>
      <aside className="space-y-5 lg:sticky lg:top-28 lg:self-start">
        <div className="rounded-3xl border border-neutral-200 p-6">
          <h2 className="text-lg font-semibold">Publication</h2>
          <p className="mt-3 text-sm leading-7 text-neutral-600">Drafts are not visible to the public. Published changes become visible immediately after saving.</p>
          {profile?.status==='PUBLISHED'&&<p className="mt-3 break-all text-sm"><Link className="font-semibold underline" to={'/p/'+profile.slug}>View public profile ↗</Link></p>}
          <div className="mt-6 space-y-3">
            {profile?.status==='PUBLISHED' ?
              <button type="button" disabled={busy||dirty} onClick={()=>statusChange('unpublish')} className="btn-outline w-full">Unpublish profile</button>:
              <button type="button" disabled={!profile||busy||dirty||!complete||!account?.emailVerified||profile.status==='SUSPENDED'}
                onClick={()=>statusChange('publish')} className="btn-primary w-full">Publish profile</button>}
            {profile?.status==='PUBLISHED'&&<button type="button" className="btn-outline w-full" onClick={()=>void navigator.clipboard.writeText(window.location.origin+'/p/'+profile.slug)}>Copy public URL</button>}
          </div>
        </div>
        <div className="rounded-3xl bg-neutral-950 p-6 text-sm leading-7 text-neutral-200">
          <h2 className="text-lg font-semibold text-white">A permanent identity</h2>
          <p className="mt-2">Your profile UUID stays the same if your public slug changes. Future NFC cards will resolve through a separate permanent token.</p>
        </div>
      </aside>
    </div>
  </main></SiteLayout>
}
export function PublicProfilePage() {
  const {slug}=useParams()
  const [view,setView]=useState<PublicProfile|null>(null)
  const [loading,setLoading]=useState(true)
  useEffect(()=>{
    let active=true
    if(!slug){setLoading(false);return}
    api.get<PublicProfile>('/profiles/'+encodeURIComponent(slug))
      .then(p=>{if(active){setView(p);document.title=p.displayName+' — StraightUp'}})
      .catch(()=>{if(active){setView(null);document.title='Profile unavailable — StraightUp'}})
      .finally(()=>{if(active)setLoading(false)})
    return()=>{active=false;document.title='StraightUp — Make every connection count.'}
  },[slug])
  return <SiteLayout><main className="container-pad min-h-[65vh] bg-neutral-50 py-12 sm:py-20">
    {loading?<p className="text-center text-sm" role="status">Loading profile…</p>:
      view?<ProfileCard profile={view}/>:
      <div className="mx-auto max-w-lg rounded-3xl border border-neutral-200 bg-white p-10 text-center">
        <h1 className="text-2xl font-semibold">Profile unavailable</h1>
        <p className="mt-4 text-sm text-neutral-600">This profile does not exist or is not currently public.</p>
        <Link to="/" className="btn-outline mt-7">Return to StraightUp</Link>
      </div>}
  </main></SiteLayout>
}
export function ProfilePreviewPage() {
  const [view,setView]=useState<PublicProfile|null>(null)
  const [hasAvatar,setHasAvatar]=useState(false)
  const [error,setError]=useState('')
  useEffect(()=>{
    Promise.all([api.get<PublicProfile>('/me/profile/preview'),api.get<PrivateProfile>('/me/profile')])
      .then(([p,own])=>{setView(p);setHasAvatar(own.hasAvatar)})
      .catch(()=>setError('Save a profile before previewing.'))
  },[])
  return <SiteLayout><main className="container-pad min-h-[65vh] bg-neutral-50 py-12 sm:py-20">
    <div className="mx-auto mb-7 flex max-w-lg flex-wrap items-center justify-between gap-4">
      <div><p className="text-xs font-bold uppercase tracking-[.2em]">Private preview</p>
        <p className="mt-1 text-sm text-neutral-600">Only visible fields are shown. This page is not published.</p></div>
      <Link to="/dashboard/profile" className="btn-outline">Back to editor</Link>
    </div>
    {error?<Alert text={error} warning/>:view?<ProfileCard profile={view} preview
      avatarSrc={hasAvatar?'/api/v1/me/profile/avatar':undefined}/>:<p role="status" className="text-center">Loading preview…</p>}
  </main></SiteLayout>
}
export function ProfileSummary() {
  const [profile,setProfile]=useState<PrivateProfile|null>(null)
  useEffect(()=>{api.get<PrivateProfile>('/me/profile').then(setProfile).catch(()=>{})},[])
  const summary=profile?[
    !!profile.displayName,!!profile.professionalTitle,
    (profile.emailPublic&&!!profile.contactEmail)||(profile.phonePublic&&!!profile.phoneNumber)||
    (profile.websitePublic&&!!profile.websiteUrl)||profile.links.some(l=>l.isPublic),
    profile.hasAvatar,
  ].filter(Boolean).length:0
  return <section className="rounded-[24px] border border-neutral-200 p-7">
    <h2 className="text-xl font-semibold">Your digital profile</h2>
    <div className="mt-5 flex flex-wrap items-center justify-between gap-3">
      <span className="rounded-full bg-neutral-100 px-4 py-2 text-xs font-semibold">{profile?.status??'NOT CREATED'}</span>
      <span className="text-sm text-neutral-600">{summary} / 4 profile elements</span>
    </div>
    <div role="progressbar" aria-label="Profile completion" aria-valuenow={summary} aria-valuemin={0} aria-valuemax={4}
      className="mt-4 h-2 overflow-hidden rounded-full bg-neutral-200">
      <div className="h-full rounded-full bg-neutral-950" style={{width:(summary/4*100)+'%'}}/>
    </div>
    <p className="mt-4 text-sm leading-7 text-neutral-600">{profile?.status==='PUBLISHED'
      ?'Your profile is publicly visible. Edit it or share your link.'
      :'Create or complete your digital identity, then publish it after email verification.'}</p>
    <div className="mt-6 flex flex-wrap gap-3"><Link to="/dashboard/profile" className="btn-primary">{profile?'Edit profile':'Create profile'}</Link>
      {profile&&<Link to="/dashboard/profile/preview" className="btn-outline">Preview</Link>}
      {profile?.status==='PUBLISHED'&&<Link to={'/p/'+profile.slug} className="btn-outline">Public profile ↗</Link>}</div>
  </section>
}
