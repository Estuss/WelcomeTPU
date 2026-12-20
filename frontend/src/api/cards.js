import { apiGet } from './client'
import { webUrl } from '../custom/model'

export function qrUrlError(url) {
  if (!webUrl(url) || /\s/.test(url)) return 'Укажите корректную ссылку, начинающуюся с http:// или https://'
  // Ограничение API и ёмкость самого большого QR-кода в байтовом режиме (уровень L).
  if (url.length > 1024 || new TextEncoder().encode(url).length > 2953) return 'Ссылка слишком длинная для QR-кода'
  return ''
}

const dateFmt = new Intl.DateTimeFormat('ru-RU', { day: 'numeric', month: 'long', year: 'numeric' })

function formatDate(iso) {
  return iso ? dateFmt.format(new Date(iso)) : ''
}

function formatTime(t) {
  return t ? t.slice(0, 5) : '' // "10:00:00" -> "10:00"
}

// Превращаем карточку из API в то, что рисуют компоненты
export function toCard(dto) {
  const card = {
    id: dto.id,
    type: dto.type,
    title: dto.title,
    text: dto.content,
    imageUrl: dto.images?.[0]?.url || null,
    sourceUrl: dto.sources?.[0]?.url || null,
  }

  const details = dto.media_details
  card.imageUrl ||= dto.person_details?.photo?.url || details?.asset?.url
    || (details?.media_type === 'PHOTO' && webUrl(details.external_url) ? details.external_url : null)
  const videoUrl = dto.video_url || (details?.media_type === 'VIDEO' ? details.external_url : null)
  if (webUrl(videoUrl)) {
    card.videoUrl = videoUrl
    card.videoCaption = details?.caption
  }

  if (dto.type === 'CUSTOM') {
    card.customPayload = dto.custom_details?.payload
    // У свободной карточки часть загруженных фото уже может быть встроена в текст.
    card.imageUrl = dto.images?.find(({ url }) => url && !card.customPayload?.includes(url))?.url ?? null
  }

  if (dto.type === 'EVENT' && (dto.event_details || dto.eventDetails)) {
    const e = dto.event_details || dto.eventDetails
    card.startDate = e.start_date ?? e.startDate
    card.endDate = e.end_date ?? e.endDate
    card.startTime = e.start_time ?? e.startTime
    card.endTime = e.end_time ?? e.endTime
    const start = formatDate(card.startDate)
    const end = formatDate(card.endDate)
    const times = [formatTime(card.startTime), formatTime(card.endTime)].filter(Boolean).join('–')
    card.date = end && end !== start ? `${start} – ${end}` : start
    card.time = times
    card.place = e.location
    card.linkUrl = e.details_url ?? e.detailsUrl
  }

  if (dto.type === 'STATISTIC' && dto.statistic_details) {
    const s = dto.statistic_details
    card.value = Number(s.value).toLocaleString('ru-RU')
    card.label = [s.unit, s.period].filter(Boolean).join(', ')
  }

  if (dto.type === 'QR' && dto.qr_details) {
    const url = dto.qr_details.target_url
    if (!qrUrlError(url)) card.qrTargetUrl = url
    else if (!card.sourceUrl && webUrl(url)) card.sourceUrl = url
    if (card.qrTargetUrl === card.sourceUrl) card.sourceUrl = null
  }

  return card
}

// GET /api/v1/cards — без schoolId приходят карточки «ТПУ в целом»
export async function getCards(schoolId) {
  const page = await apiGet('/cards', { school_id: schoolId, size: 1000 })
  return page.content.map(toCard)
}

// Tomsk local time: event dates and times are supplied without an offset.
export function upcomingEvents(cards, now = new Date()) {
  const parts = new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Asia/Tomsk', year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23',
  }).format(now).replace(' ', 'T')
  const start = (c) => `${c.startDate}T${c.startTime || '00:00:00'}`
  return cards.filter((c) => c.type === 'EVENT' && c.startDate && (
    c.startTime ? start(c) >= parts : c.startDate >= parts.slice(0, 10)
  )).sort((a, b) => start(a).localeCompare(start(b))).slice(0, 4)
}

export async function getCategoryCards(schoolId) {
  // Use the same query as the existing card viewer first.
  try {
    return await getCards(schoolId)
  } catch (error) {
    if (error.status !== 400) throw error
  }
  // Some deployments limit page size. Avoid the optional seed parameter.
  const cards = new Map()
  const size = 20
  for (let page = 0; ; page += 1) {
    const result = await apiGet('/cards', { school_id: schoolId, size, page })
    const before = cards.size
    for (const dto of result.content) cards.set(dto.id, toCard(dto))
    if (result.last === true || (Number.isInteger(result.totalPages) && page + 1 >= result.totalPages)
      || !result.content.length || cards.size === before || (result.totalPages == null && result.last == null && result.content.length < size)) break
  }
  return [...cards.values()]
}
