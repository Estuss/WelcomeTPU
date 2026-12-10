export const TYPE_NAMES = {
  FACT: 'Факт',
  STORY: 'История',
  EVENT: 'Мероприятие',
  STATISTIC: 'Статистика',
  PERSON: 'Персона',
  MEDIA: 'Медиа',
  QR: 'QR-код',
  CUSTOM: 'Свободная карточка',
}

// "2026-11-25T10:00:00Z" -> "25.11.26"
export function shortDate(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  const dd = String(d.getDate()).padStart(2, '0')
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  const yy = String(d.getFullYear()).slice(-2)
  return `${dd}.${mm}.${yy}`
}
