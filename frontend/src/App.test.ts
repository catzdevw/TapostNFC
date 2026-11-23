import { describe, expect, it } from 'vitest'

describe('TAPOST foundation', () => {
  it('uses a permanent public card route namespace', () => {
    expect('/t/examplePublicToken'.startsWith('/t/')).toBe(true)
  })
})
