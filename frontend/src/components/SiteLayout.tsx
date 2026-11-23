import { useState } from 'react'
import { Link, NavLink } from 'react-router-dom'
import type { ReactNode } from 'react'
import { useAuth } from '../auth/AuthContext'

const nav = [
  { to: '/products', label: 'Cards' },
  { to: '/how-it-works', label: 'How it works' },
  { to: '/faq', label: 'FAQ' },
  { to: '/support', label: 'Support' },
]
export function Brand() {
  return <Link to="/" className="font-black tracking-[-.085em] text-[1.6rem] leading-none"
    aria-label="TAPOST home">TAPOST<span className="text-neutral-400">.</span></Link>
}
export function SiteLayout({ children }: { children: ReactNode }) {
  const [open, setOpen] = useState(false)
  const { account } = useAuth()
  return <div className="flex min-h-screen flex-col bg-white text-neutral-950">
    <header className="sticky top-0 z-40 border-b border-neutral-200 bg-white/95 backdrop-blur-md">
      <nav className="mx-auto flex h-[76px] max-w-7xl items-center justify-between gap-6 px-5 sm:px-8" aria-label="Primary navigation">
        <Brand/>
        <div className="hidden items-center gap-7 md:flex">
          {nav.map(item => <NavLink key={item.to} to={item.to} className={({ isActive }) =>
            'text-sm font-medium transition hover:text-black ' + (isActive ? 'text-black' : 'text-neutral-500')}>
            {item.label}</NavLink>)}
        </div>
        <div className="hidden items-center gap-3 md:flex">
          <Link to={account ? account.role === 'ADMIN' ? '/admin' : '/dashboard' : '/login'}
            className="rounded-full px-4 py-2 text-sm font-semibold hover:bg-neutral-100">
            {account ? 'Dashboard' : 'Sign in'}
          </Link>
          <Link to="/order" className="rounded-full bg-neutral-950 px-5 py-3 text-sm font-semibold text-white hover:bg-neutral-800">Get your card <span aria-hidden>↗</span></Link>
        </div>
        <button type="button" aria-label={open ? 'Close menu' : 'Open menu'} aria-expanded={open}
          aria-controls="mobile-menu" onClick={() => setOpen(!open)}
          className="inline-flex min-h-11 min-w-11 items-center justify-center rounded-xl border border-neutral-300 md:hidden">
          <span aria-hidden className="text-xl">{open ? '×' : '☰'}</span>
        </button>
      </nav>
      {open && <div id="mobile-menu" className="border-t border-neutral-200 bg-white p-5 md:hidden">
        <div className="flex flex-col gap-2" onClick={() => setOpen(false)}>
          {nav.map(item => <Link className="rounded-xl px-4 py-3 font-medium hover:bg-neutral-100" key={item.to} to={item.to}>{item.label}</Link>)}
          <Link className="rounded-xl px-4 py-3 font-medium hover:bg-neutral-100" to={account ? '/dashboard' : '/login'}>{account ? 'Dashboard' : 'Sign in'}</Link>
          <Link className="rounded-xl bg-black px-4 py-3 text-center font-semibold text-white" to="/order">Request a card</Link>
        </div>
      </div>}
    </header>
    <main className="flex-1">{children}</main>
    <footer className="border-t border-neutral-200 bg-neutral-50">
      <div className="mx-auto grid max-w-7xl gap-10 px-5 py-14 sm:px-8 md:grid-cols-3">
        <div><Brand/><p className="mt-4 max-w-xs text-sm leading-7 text-neutral-600">Connect the real world to a digital introduction. Tap or scan. Stay connected.</p></div>
        <div><h2 className="mb-4 font-semibold">Explore</h2>
          <div className="flex flex-col items-start gap-3 text-sm text-neutral-600">
            <Link to="/products">Cards</Link><Link to="/how-it-works">How it works</Link>
            <Link to="/faq">FAQ</Link><Link to="/order">Order inquiry</Link></div></div>
        <div><h2 className="mb-4 font-semibold">Information</h2>
          <div className="flex flex-col items-start gap-3 text-sm text-neutral-600">
            <Link to="/support">Support</Link><Link to="/privacy">Privacy (draft)</Link><Link to="/terms">Terms (draft)</Link></div></div>
      </div>
      <div className="mx-auto flex max-w-7xl flex-wrap justify-between gap-2 border-t border-neutral-200 px-5 py-6 text-xs text-neutral-500 sm:px-8">
        <span>© {new Date().getFullYear()} TAPOST. All rights reserved.</span><span>NFC + QR. One permanent link.</span>
      </div>
    </footer>
  </div>
}
export function SectionIntro({ eyebrow, title, children }: {
  eyebrow: string; title: string; children?: ReactNode
}) {
  return <div className="max-w-3xl">
    <p className="mb-4 text-xs font-bold uppercase tracking-[.23em] text-neutral-500">{eyebrow}</p>
    <h2 className="text-4xl font-semibold leading-[1.07] tracking-[-.055em] sm:text-5xl">{title}</h2>
    {children && <p className="mt-5 max-w-2xl text-base leading-8 text-neutral-600">{children}</p>}
  </div>
}
export function PrimaryLink({ to, children }: { to: string; children: ReactNode }) {
  return <Link to={to} className="inline-flex min-h-12 items-center justify-center rounded-full bg-neutral-950 px-7 py-3 text-sm font-semibold text-white transition hover:bg-neutral-700">
    {children} <span className="ml-3" aria-hidden>↗</span></Link>
}
export function SecondaryLink({ to, children }: { to: string; children: ReactNode }) {
  return <Link to={to} className="inline-flex min-h-12 items-center justify-center rounded-full border border-neutral-300 px-7 py-3 text-sm font-semibold transition hover:bg-neutral-100">
    {children} <span className="ml-3" aria-hidden>→</span></Link>
}
