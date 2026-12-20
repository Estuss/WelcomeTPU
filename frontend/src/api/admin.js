import { ApiError, apiDelete, apiGet, apiPost, apiPut, apiUpload } from './client'

// ---------- вход ----------
// GET /auth/me — 401, если не вошли
export const getMe = () => apiGet('/auth/me')
// GET /auth/login — адрес страницы входа oauth.tpu.ru
export const getLoginUrl = () => apiGet('/auth/login').then((r) => r.authorization_url)
export const logout = () => apiPost('/auth/logout')

export const getAdministrators = () => apiGet('/admin/admins')
export const addAdministrator = (userId) => apiPost('/admin/admins', { user_id: userId })
export const deleteAdministrator = (userId) => apiDelete(`/admin/admins/${encodeURIComponent(userId)}`)

// ---------- карточки ----------
export const PAGE_SIZE = 9

// GET /cards/types — типы и отображаемые названия из backend enum
export const getCardTypes = () => apiGet('/cards/types')

// GET /admin/cards — список для админки (вместе с черновиками)
// published: true | false | '' (все), sort: например 'created_at,desc'
export function getAdminCards({ page = 0, search, type, schoolId, published, sort }) {
  return apiGet('/admin/cards', { page, size: PAGE_SIZE, search, type, school_id: schoolId, published, sort })
}

// GET /admin/backup — файл .sql с копией базы. Скачиваем через blob,
// чтобы при ошибке показать сообщение, а не уходить на страницу с JSON.
export function importCardBackup(file) {
  const form = new FormData()
  form.append('file', file)
  return apiUpload('/admin/backup/import', form)
}

export async function downloadBackup() {
  let response
  try {
    response = await fetch('/api/v1/admin/backup')
  } catch {
    throw new ApiError('Нет связи с сервером', 0)
  }
  if (!response.ok) {
    let problem = {}
    try {
      problem = await response.json()
    } catch {
      /* тела может не быть */
    }
    throw new ApiError(problem.detail || `Ошибка сервера (${response.status})`, response.status)
  }
  const match = /filename="?([^";]+)"?/.exec(response.headers.get('Content-Disposition') || '')
  const filename = match ? match[1] : 'welcomtpu-backup.sql'
  const url = URL.createObjectURL(await response.blob())
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

export const getCardHistory = (id) => apiGet(`/admin/cards/${encodeURIComponent(id)}/history`)

export async function getCard(id) {
  try {
    return await apiGet(`/cards/${encodeURIComponent(id)}`)
  } catch (error) {
    if (error.status !== 404) throw error
    // У черновиков и запланированных карточек нет публичной страницы.
    const revisions = await getCardHistory(id)
    if (revisions[0]?.snapshot) return revisions[0].snapshot
    throw error
  }
}

export const createCard = (body) => apiPost('/admin/cards', body)
export const updateCard = (id, body) => apiPut(`/admin/cards/${id}`, body)
export const deleteCard = (id) => apiDelete(`/admin/cards/${id}`)

// POST /admin/cards/{id}/images — картинка привязывается к уже созданной карточке
export function uploadCardImage(cardId, file, altText) {
  const form = new FormData()
  form.append('file', file)
  if (altText) form.append('alt_text', altText)
  return apiUpload(`/admin/cards/${cardId}/images`, form)
}
export const deleteCardImage = (cardId, assetId) => apiDelete(`/admin/cards/${cardId}/images/${assetId}`)
