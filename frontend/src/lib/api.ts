export type Account = {
  id: string
  displayName: string
  email: string
  role: 'CUSTOMER' | 'ADMIN'
  emailVerified: boolean
  createdAt: string
}

export type Receipt = {
  reference: string
  fulfillmentStatus: 'PENDING_REVIEW'
  paymentStatus: 'UNPAID'
}

export type OrderInput = {
  customerName: string
  email: string
  contactNumber: string
  productCode: string
  quantity: number
  customizationPreferences: string
  businessName: string
  deliveryDetails: string
  additionalMessage: string
  privacyAccepted: boolean
}

export type AdminOrder = OrderInput & {
  id: string
  hasArtwork: boolean
  reference: string
  fulfillmentStatus: string
  paymentStatus: string
  createdAt: string
}
export type Page<T> = { content: T[]; totalElements: number; totalPages: number; number: number }

export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string,
    public fieldErrors: Record<string, string> = {}) {
    super(message)
    this.name = 'ApiError'
  }
}

let csrf: { headerName: string; token: string } | null = null

export async function csrfToken() {
  if (csrf) return csrf
  const response = await fetch('/api/v1/auth/csrf', { credentials: 'same-origin', cache: 'no-store' })
  if (!response.ok) throw new ApiError(response.status, 'CSRF_UNAVAILABLE', 'Cannot initialize security token.')
  csrf = await response.json() as { headerName: string; token: string }
  return csrf
}

export function clearCsrf() { csrf = null }

async function request<T>(path: string, method: 'GET' | 'POST' | 'PATCH' | 'DELETE', payload?: unknown,
  options: { idempotencyKey?: string; artwork?: File; } = {}): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  let body: BodyInit | undefined
  if (method !== 'GET') {
    const token = await csrfToken()
    headers[token.headerName] = token.token
    if (options.idempotencyKey) headers['Idempotency-Key'] = options.idempotencyKey
    if (options.artwork) {
      const data = new FormData()
      data.append('order', new Blob([JSON.stringify(payload)], { type: 'application/json' }))
      data.append('artwork', options.artwork)
      body = data
    } else {
      headers['Content-Type'] = 'application/json'
      body = JSON.stringify(payload ?? {})
    }
  }
  let response: Response
  try {
    response = await fetch('/api/v1' + path, {
      method, headers, body, credentials: 'same-origin', cache: 'no-store',
    })
  } catch {
    throw new ApiError(0, 'NETWORK_ERROR', 'Cannot reach StraightUp. Check your connection and try again.')
  }
  if (!response.ok) {
    const payload = await response.json().catch(() => ({})) as {
      code?: string; message?: string; fieldErrors?: Record<string, string>
    }
    if (response.status === 403 && method !== 'GET') clearCsrf()
    throw new ApiError(response.status, payload.code ?? 'REQUEST_FAILED',
      payload.message ?? 'Something went wrong. Please try again.', payload.fieldErrors)
  }
  if(response.status===204) return undefined as T
  return response.json() as Promise<T>
}

export const api = {
  get: <T>(path: string) => request<T>(path, 'GET'),
  post: <T>(path: string, data?: unknown, options?: { idempotencyKey?: string; artwork?: File }) =>
    request<T>(path, 'POST', data, options),
  patch: <T>(path: string, data: unknown) => request<T>(path, 'PATCH', data),
  remove: <T>(path: string) => request<T>(path, 'DELETE'),
  async upload<T>(path: string, file: File): Promise<T> {
    const token = await csrfToken()
    const data = new FormData()
    data.append('file', file)
    const response = await fetch('/api/v1'+path, {
      method:'POST', credentials:'same-origin', cache:'no-store',
      headers: { [token.headerName]:token.token, Accept:'application/json' }, body:data,
    }).catch(() => { throw new ApiError(0,'NETWORK_ERROR','Cannot reach StraightUp.') })
    if(!response.ok) {
      const parsed = await response.json().catch(() => ({})) as {code?:string;message?:string}
      throw new ApiError(response.status,parsed.code ?? 'UPLOAD_FAILED',parsed.message ?? 'Unable to upload image.')
    }
    return response.json() as Promise<T>
  },
}
