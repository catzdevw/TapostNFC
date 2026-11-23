import { describe, expect, it } from 'vitest'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { AuthProvider } from './auth/AuthContext'
import App from './App'

function renderAt(path:string):string {
  return renderToStaticMarkup(createElement(MemoryRouter,
    {initialEntries:[path]},createElement(AuthProvider,null,createElement(App))))
}
describe('TAPOST Phase 1 navigation',()=>{
  it('renders the full public home with useful CTAs',()=>{
    const page=renderAt('/')
    expect(page).toContain('One card.')
    expect(page).toContain('Every connection.')
    expect(page).toContain('/products')
    expect(page).toContain('/order')
  })
  it('renders products, process and information pages',()=>{
    expect(renderAt('/products')).toContain('Request a Quote')
    expect(renderAt('/how-it-works')).toContain('Activate ownership')
    expect(renderAt('/faq')).toContain('What is an NFC card?')
    expect(renderAt('/privacy')).toContain('owner/legal approval required')
    expect(renderAt('/terms')).toContain('Inquiries are not purchases')
  })
  it('provides real form routes',()=>{
    expect(renderAt('/order')).toContain('Submit order inquiry')
    expect(renderAt('/register')).toContain('Create your TAPOST account')
    expect(renderAt('/login')).toContain('Sign in')
    expect(renderAt('/forgot-password')).toContain('Send reset instructions')
  })
  it('reserves card URLs without pretending activation exists',()=>{
    expect(renderAt('/t/aPublicToken')).toContain('not yet active')
  })
  it('denies dashboard rendering until an authenticated session loads',()=>{
    expect(renderAt('/dashboard')).toContain('Checking your session')
    expect(renderAt('/admin')).toContain('Checking your session')
  })
})
