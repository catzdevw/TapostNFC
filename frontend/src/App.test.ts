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
describe('StraightUp navigation',()=>{
  it('renders the full public home with useful CTAs',()=>{
    const page=renderAt('/')
    expect(page).toContain('Make every')
    expect(page).toContain('connection count.')
    expect(page).toContain('StraightUp empowers businesses to grow through smart NFC products and connected digital experiences that simplify customer interactions, strengthen engagement, and create new business opportunities.')
    expect(page).toContain('Explore our products')
    expect(page).toContain('/brand/wordmark.webp')
    expect(page).toContain('/brand/review-at-counter.webp')
    expect(page).toContain('/products')
    expect(page).toContain('/order')
  })
  it('renders products, process and information pages',()=>{
    const products=renderAt('/products')
    expect(products).toContain('/brand/card-collection.webp')
    expect(products).toContain('/brand/card-collection-minimal.webp')
    expect(products).toContain('Request a Quote')
    expect(renderAt('/how-it-works')).toContain('Activate ownership')
    expect(renderAt('/faq')).toContain('What is an NFC card?')
    expect(renderAt('/privacy')).toContain('owner/legal approval required')
    expect(renderAt('/terms')).toContain('Inquiries are not purchases')
  })
  it('provides real form routes',()=>{
    expect(renderAt('/order')).toContain('Submit order inquiry')
    expect(renderAt('/register')).toContain('Create your StraightUp account')
    expect(renderAt('/login')).toContain('Sign in')
    expect(renderAt('/forgot-password')).toContain('Send reset instructions')
  })
  it('does not intercept server-owned NFC resolver routes',()=>{
    expect(renderAt('/t/aPublicToken')).toContain('Page not found')
  })
  it('renders the explicit private activation flow',()=>{
    expect(renderAt('/activate')).toContain('Activate your StraightUp card')
  })
  it('protects customer and admin card management screens',()=>{
    expect(renderAt('/dashboard/cards')).toContain('Checking your session')
    expect(renderAt('/admin/cards')).toContain('Checking your session')
  })
  it('denies dashboard rendering until an authenticated session loads',()=>{
    expect(renderAt('/dashboard')).toContain('Checking your session')
    expect(renderAt('/admin')).toContain('Checking your session')
  })
})
