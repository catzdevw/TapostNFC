import { useEffect, useState } from 'react'
import { Link, Route, Routes } from 'react-router-dom'
import type { ReactNode } from 'react'

type Health = { status: string; service: string }

function Shell({ children }: { children: ReactNode }) {
  return <div className="min-h-screen bg-white text-neutral-950">
    <header className="border-b border-neutral-200"><nav className="mx-auto flex max-w-6xl items-center justify-between px-6 py-5" aria-label="Main navigation"><Link to="/" className="text-2xl font-black tracking-[-.09em]">TAPOST<span className="text-neutral-400">.</span></Link><span className="rounded-full border border-neutral-200 px-3 py-1 text-xs font-medium">FOUNDATION / 001</span></nav></header>
    {children}
    <footer className="mx-auto max-w-6xl border-t border-neutral-200 px-6 py-6 text-sm text-neutral-500">© TAPOST · NFC-connected identities</footer>
  </div>
}
function Home() {
  const [health, setHealth] = useState('Checking API…')
  useEffect(() => {
    const controller = new AbortController()
    fetch('/api/v1/system/ping', { signal: controller.signal })
      .then(async response => { if (!response.ok) throw new Error('API unavailable'); return response.json() as Promise<Health> })
      .then(data => setHealth(data.status === 'ok' ? 'API connected' : 'API unavailable'))
      .catch(error => { if (error.name !== 'AbortError') setHealth('API unavailable — start the backend') })
    return () => controller.abort()
  }, [])
  return <Shell><main className="mx-auto max-w-6xl px-6 py-24 sm:py-32"><p className="mb-6 text-xs font-bold uppercase tracking-[.25em] text-neutral-500">A more connected introduction</p><h1 className="max-w-4xl text-6xl font-semibold leading-[.98] tracking-[-.065em] sm:text-8xl">One card.<br/>Every connection.</h1><p className="mt-8 max-w-xl text-lg leading-8 text-neutral-600">TAPOST links a physical NFC card and QR code to a permanent digital identity. Update your profile, not your card.</p><div className="mt-12 flex flex-wrap gap-3"><div className="rounded-full bg-neutral-950 px-5 py-3 text-sm font-semibold text-white">Platform foundation in progress</div><span className="rounded-full border border-neutral-300 px-5 py-3 text-sm" role="status">{health}</span></div><div className="mt-20 grid gap-5 border-t border-neutral-200 pt-8 text-sm text-neutral-600 sm:grid-cols-3"><p><strong className="block pb-2 text-neutral-950">01 / Public</strong>Brand site and digital identities</p><p><strong className="block pb-2 text-neutral-950">02 / Customer</strong>Profile and card management</p><p><strong className="block pb-2 text-neutral-950">03 / Admin</strong>Operations and fulfillment</p></div></main></Shell>
}
function Placeholder({ title }: { title: string }) {
  return <Shell><main className="mx-auto max-w-6xl px-6 py-28"><p className="text-xs uppercase tracking-widest text-neutral-500">Coming in a later phase</p><h1 className="mt-4 text-5xl font-bold tracking-tight">{title}</h1><p className="mt-5 max-w-xl text-neutral-600">This route is reserved. Authentication, ownership rules, and business workflows are not implemented in Phase 0.</p><Link className="mt-8 inline-block underline" to="/">Return home</Link></main></Shell>
}
export default function App() {
  return <Routes><Route path="/" element={<Home/>}/><Route path="/dashboard/*" element={<Placeholder title="Customer portal"/>}/><Route path="/admin/*" element={<Placeholder title="Admin portal"/>}/><Route path="/t/:publicToken" element={<Placeholder title="Digital identity"/>}/><Route path="*" element={<Placeholder title="Page not found"/>}/></Routes>
}
