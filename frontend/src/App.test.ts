import { describe, expect, it } from 'vitest'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import App from './App'

function renderAt(path: string): string {
  return renderToStaticMarkup(createElement(
    MemoryRouter,
    { initialEntries: [path] },
    createElement(App),
  ))
}

describe('TAPOST Phase 0 navigation', () => {
  it('renders the public landing page at the root route', () => {
    const page = renderAt('/')
    expect(page).toContain('One card.')
    expect(page).toContain('Every connection.')
  })

  it('reserves NFC card routes without claiming to activate cards', () => {
    const page = renderAt('/t/aPublicToken')
    expect(page).toContain('Digital identity')
    expect(page).toContain('not implemented in Phase 0')
  })

  it('shows separate customer and admin portal placeholders', () => {
    expect(renderAt('/dashboard')).toContain('Customer portal')
    expect(renderAt('/admin')).toContain('Admin portal')
  })

  it('shows a missing-page state for unknown URLs', () => {
    expect(renderAt('/missing')).toContain('Page not found')
  })
})
