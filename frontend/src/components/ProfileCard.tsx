import type { ReactNode } from 'react'
import type { PublicProfile } from '../pages/ProfileTypes'

function Action({ href, children, primary=false }: {href:string;children:ReactNode;primary?:boolean}) {
  return <a href={href} target={href.startsWith('https://') || href.startsWith('http://') ? '_blank' : undefined}
    rel="noopener noreferrer" className={primary
      ? 'inline-flex min-h-12 items-center justify-center rounded-full bg-neutral-950 px-6 text-sm font-semibold text-white hover:bg-neutral-700'
      : 'inline-flex min-h-12 items-center justify-center rounded-full border border-neutral-300 px-6 text-sm font-semibold hover:bg-neutral-100'}>
    {children}</a>
}
export function ProfileCard({profile,preview=false,avatarSrc}:{profile:PublicProfile;preview?:boolean;avatarSrc?:string}) {
  const initial=profile.displayName.trim().charAt(0).toUpperCase() || 'T'
  const contact=profile.contactEmail ? 'mailto:'+profile.contactEmail : profile.phoneNumber ? 'tel:'+profile.phoneNumber.replace(/[^+0-9]/g,'') : profile.websiteUrl
  return <article className="mx-auto w-full max-w-lg overflow-hidden rounded-[28px] border border-neutral-200 bg-white shadow-sm">
    <div className="h-20 bg-neutral-950" aria-hidden="true"/>
    <div className="relative px-6 pb-8 sm:px-9">
      <div className="-mt-11 flex h-[88px] w-[88px] items-center justify-center overflow-hidden rounded-3xl border-4 border-white bg-neutral-200 text-3xl font-bold text-neutral-900">
        {(avatarSrc || profile.avatarUrl) ?
          <img className="h-full w-full object-cover" alt={profile.displayName + ' profile photo'}
            src={avatarSrc || profile.avatarUrl || undefined}/> :
          <span aria-label="Profile monogram">{initial}</span>}
      </div>
      <div className="mt-6">
        <p className="text-xs font-semibold uppercase tracking-[.16em] text-neutral-500">StraightUp Digital Profile</p>
        <h1 className="mt-3 break-words text-3xl font-semibold tracking-[-.05em]">{profile.displayName}</h1>
        {profile.professionalTitle && <p className="mt-2 text-base font-medium">{profile.professionalTitle}</p>}
        {profile.businessName && <p className="mt-1 text-sm text-neutral-600">{profile.businessName}</p>}
        {profile.biography && <p className="mt-6 whitespace-pre-line break-words text-sm leading-7 text-neutral-600">{profile.biography}</p>}
      </div>
      <div className="mt-8 flex flex-wrap gap-3">
        {contact && <Action href={contact} primary>{profile.contactEmail?'Send a message':profile.phoneNumber?'Call now':'Visit website'}</Action>}
        {!preview && <Action href={'/api/v1/profiles/'+encodeURIComponent(profile.slug)+'/vcard'}>Save contact ↓</Action>}
        {preview && <span className="inline-flex min-h-12 items-center rounded-full border border-dashed border-neutral-300 px-6 text-sm text-neutral-500">Save contact available when published</span>}
      </div>
      <div className="mt-8 space-y-3">
        {profile.websiteUrl && <a href={profile.websiteUrl} target="_blank" rel="noopener noreferrer" className="flex min-h-12 items-center justify-between rounded-xl border border-neutral-200 px-5 py-3 text-sm font-semibold hover:bg-neutral-50">Website <span aria-hidden="true">↗</span></a>}
        {profile.links.map((link,i) => <a key={link.url+'-'+i} href={link.url} target="_blank" rel="noopener noreferrer"
          className="flex min-h-12 items-center justify-between gap-3 rounded-xl border border-neutral-200 px-5 py-3 text-sm font-semibold hover:bg-neutral-50">
          <span className="break-words">{link.label}</span><span aria-hidden="true">↗</span></a>)}
      </div>
      {profile.address && <p className="mt-7 whitespace-pre-line text-sm leading-7 text-neutral-600"><strong>Location</strong><span className="mt-1 block">{profile.address}</span></p>}
      <div className="mt-10 border-t border-neutral-200 pt-5 text-center text-xs font-medium text-neutral-500">Connected by <span className="font-black tracking-[-.07em] text-neutral-900">StraightUp.</span></div>
    </div>
  </article>
}
