export class ApiError extends Error {
  constructor(message, status) {
    super(message)
    this.status = status
  }
}

async function read(response) {
  const text = await response.text()
  let body = null
  if (text) {
    try {
      body = JSON.parse(text)
    } catch {
      body = { error: text }
    }
  }
  if (!response.ok) {
    throw new ApiError(body?.error || `O pedido falhou (${response.status}).`, response.status)
  }
  return body
}

export function fetchNode() {
  return fetch('/api/node').then(read)
}

export function fetchMedia() {
  return fetch('/api/media').then(read)
}

export function fetchItem(cid) {
  return fetch(`/api/media/${encodeURIComponent(cid)}`).then(read)
}

export function previewFile(file) {
  const body = new FormData()
  body.append('file', file)
  return fetch('/api/media/preview', { method: 'POST', body }).then(read)
}

export function catalogFile(file, name) {
  const body = new FormData()
  body.append('file', file)
  if (name) body.append('name', name)
  return fetch('/api/media', { method: 'POST', body }).then(read)
}

export function verifyItem(cid) {
  return fetch(`/api/media/${encodeURIComponent(cid)}/verify`, { method: 'POST' }).then(read)
}

export function retryPin(cid) {
  return fetch(`/api/media/${encodeURIComponent(cid)}/pin`, { method: 'POST' }).then(read)
}

export function thumbnailUrl(cid) {
  return `/api/media/${encodeURIComponent(cid)}/thumbnail`
}

export function contentUrl(cid) {
  return `/api/media/${encodeURIComponent(cid)}/content`
}

export function ipfsUrl(cid) {
  return `/api/media/${encodeURIComponent(cid)}/ipfs`
}

export function groupCid(cid) {
  return (cid || '').replace(/(.{8})/g, '$1 ').trim()
}

export function formatBytes(size) {
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KiB`
  return `${(size / (1024 * 1024)).toFixed(1)} MiB`
}
