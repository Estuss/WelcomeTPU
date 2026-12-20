import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { createCard, deleteCard, getCard, getCardTypes, updateCard, uploadCardImage } from '../api/admin'
import { getSchools } from '../api/schools'
import { ArrowLeft } from '../components/Icons'

import { emptyPayload, readDocument, webUrl } from '../custom/model'
import { saveCustom } from '../custom/saveCustom'
import { qrUrlError, toCard } from '../api/cards'
import CardPreview from './CardPreview'
import CalendarDatePicker from './CalendarDatePicker'
import { TYPE_NAMES, isPublicationScheduled, toLocalDateTime } from './format'
import ConfirmDialog from './ConfirmDialog'
import CardHistory from './CardHistory'

const CustomEditor = lazy(() => import('../custom/CustomEditor'))

const MAX_IMAGE_MB = 10
const IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/webp'] // что принимает бэкенд

const EMPTY = {
  school: '', // '' не выбрано, 'tpu' — "ТПУ в целом", иначе id школы
  type: '',
  title: '',
  content: '',
  source: '',
  date: '',
  endDate: '',
  time: '',
  place: '',
  value: '',
  unit: '',
  period: '',
  personName: '',
  achievements: '',
  mediaType: 'PHOTO',
  mediaUrl: '',
  qrTargetUrl: '',
  customPayload: emptyPayload,
  scheduled: false,
  publishDate: '',
  publishTime: '',
}

// "10:00 - 14:00" -> { start: "10:00", end: "14:00" }
function parseTime(text) {
  const m = text.trim().match(/^(\d{1,2}:\d{2})\s*(?:[-–—]\s*(\d{1,2}:\d{2}))?$/)
  if (!m) return null
  const pad = (t) => (t.length === 4 ? '0' + t : t) + ':00'
  return { start: pad(m[1]), end: m[2] ? pad(m[2]) : null }
}

// Карточка с сервера -> значения полей формы
function toForm(card) {
  const scheduled = isPublicationScheduled(card)
  const [publishDate, publishTime] = scheduled ? toLocalDateTime(card.publish_at).split('T') : ['', '']
  const f = {
    ...EMPTY,
    school: card.school_id == null ? 'tpu' : String(card.school_id),
    type: card.type,
    title: card.title,
    content: card.content,
    source: card.sources?.[0]?.url || '',
    scheduled,
    publishDate,
    publishTime,
  }
  if (card.event_details) {
    const e = card.event_details
    f.date = e.start_date || ''
    f.endDate = e.end_date || ''
    f.time = [e.start_time, e.end_time].filter(Boolean).map((t) => t.slice(0, 5)).join(' - ')
    f.place = e.location || ''
    f.source = e.details_url || f.source
  }
  if (card.statistic_details) {
    const s = card.statistic_details
    f.value = s.value != null ? String(s.value) : ''
    f.unit = s.unit || ''
    f.period = s.period || ''
  }
  if (card.person_details) {
    f.personName = card.person_details.full_name || ''
    f.achievements = card.person_details.achievements || ''
  }
  if (card.media_details) {
    f.mediaType = card.media_details.media_type || 'PHOTO'
    f.mediaUrl = card.media_details.external_url || ''
  }
  if (card.qr_details) {
    f.qrTargetUrl = card.qr_details.target_url || ''
  }
  if (card.custom_details?.payload) f.customPayload = card.custom_details.payload
  return f
}

function ChevronDown() {
  return (
    <svg className="field__chevron" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M5 9l7 7 7-7" />
    </svg>
  )
}

function UploadIcon() {
  return (
    <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M12 16V4M7 8l5-5 5 5M4 15v4a1 1 0 001 1h14a1 1 0 001-1v-4" />
    </svg>
  )
}

function ImageIcon() {
  return (
    <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <rect x="3" y="3" width="18" height="18" rx="2" />
      <circle cx="9" cy="9" r="1.5" />
      <path d="M21 16l-5-5-9 9" />
    </svg>
  )
}

function Field({ label, htmlFor, required, error, children, className = '' }) {
  return (
    <div className={`field ${error ? 'field--error' : ''} ${className}`}>
      <label className="field__label" htmlFor={htmlFor}>
        {label}
        {required && <span className="field__req"> *</span>}
      </label>
      {children}
      {error && <div className="field__error">{error}</div>}
    </div>
  )
}

// Блок "Медиа": загрузка картинки или превью уже загруженной
function Media({ className, previewUrl, hasImage, onPick, error }) {
  const inputRef = useRef(null)
  const [drag, setDrag] = useState(false)

  const open = () => inputRef.current?.click()
  const onDrop = (e) => {
    e.preventDefault()
    setDrag(false)
    if (e.dataTransfer.files?.[0]) onPick(e.dataTransfer.files[0])
  }

  return (
    <section className={`panel media ${className}`}>
      <h2 className="panel__title">Медиа</h2>
      <input
        ref={inputRef}
        type="file"
        accept={IMAGE_TYPES.join(',')}
        hidden
        onChange={(e) => {
          if (e.target.files?.[0]) onPick(e.target.files[0])
          e.target.value = ''
        }}
      />
      {hasImage ? (
        <>
          <div className="media__preview">
            {previewUrl ? <img src={previewUrl} alt="" /> : <ImageIcon />}
          </div>
          <button type="button" className="btn btn--outline btn--block" onClick={open}>Изменить изображение</button>
        </>
      ) : (
        <button
          type="button"
          className={`media__drop${drag ? ' media__drop--drag' : ''}`}
          onClick={open}
          onDragOver={(e) => { e.preventDefault(); setDrag(true) }}
          onDragLeave={() => setDrag(false)}
          onDrop={onDrop}
        >
          <UploadIcon />
          <strong>Загрузить изображение</strong>
          <span>PNG, JPG или WEBP (макс. {MAX_IMAGE_MB} МБ)</span>
        </button>
      )}
      {error && <div className="field__error">{error}</div>}
    </section>
  )
}

// на телефоне подсказки в списках короче, иначе не помещаются
function useIsMobile() {
  const query = '(max-width: 767px)'
  const [mobile, setMobile] = useState(() => window.matchMedia(query).matches)
  useEffect(() => {
    const mq = window.matchMedia(query)
    const onChange = () => setMobile(mq.matches)
    mq.addEventListener('change', onChange)
    return () => mq.removeEventListener('change', onChange)
  }, [])
  return mobile
}

function AdminCardFormPage() {
  const { id } = useParams()
  return <AdminCardForm key={id ?? 'new'} id={id} />
}

function AdminCardForm({ id }) {
  const isMobile = useIsMobile()
  const isNew = !id
  const navigate = useNavigate()
  const location = useLocation()
  const cardsList = { pathname: '/admin', search: location.search }

  const [schools, setSchools] = useState([])
  const [typeOptions, setTypeOptions] = useState(
    Object.entries(TYPE_NAMES).map(([code, label]) => ({ code, label })),
  )
  const [card, setCard] = useState(location.state?.card ?? null) // исходная карточка при редактировании
  const [loadStatus, setLoadStatus] = useState(isNew || location.state?.card ? 'ready' : 'loading')
  const [loadError, setLoadError] = useState('')
  const [form, setForm] = useState(() => (location.state?.card ? toForm(location.state.card) : EMPTY))
  const [file, setFile] = useState(null)
  const [filePreview, setFilePreview] = useState('')
  const [errors, setErrors] = useState({})
  const [serverError, setServerError] = useState(location.state?.saveError ?? '')
  const [customFiles] = useState(() => new Map())
  const saveSession = useRef({ id, uploads: new Map() })
  useEffect(() => () => { for (const url of customFiles.keys()) URL.revokeObjectURL(url) }, [customFiles])
  const [saving, setSaving] = useState(false)
  const [deleteConfirmOpen, setDeleteConfirmOpen] = useState(false)

  useEffect(() => {
    getSchools().then(setSchools).catch(() => {})
    getCardTypes().then((items) => {
      if (Array.isArray(items)) {
        setTypeOptions(items.map(({ code, label }) => ({ code, label: TYPE_NAMES[code] || label || code })))
      }
    }).catch(() => {})
  }, [])

  // открыли ссылку на редактирование напрямую: грузим карточку с сервера
  useEffect(() => {
    if (isNew || card) return
    let active = true
    getCard(id)
      .then((c) => {
        if (!active) return
        setCard(c)
        setForm(toForm(c))
        setLoadStatus('ready')
      })
      .catch((e) => {
        if (!active) return
        setLoadError(e.status === 404 ? 'Карточка не найдена. Попробуйте открыть её из списка.' : e.message)
        setLoadStatus('error')
      })
    return () => { active = false }
  }, [id, isNew, card])

  // превью выбранного файла
  useEffect(() => {
    return () => {
      if (filePreview) URL.revokeObjectURL(filePreview)
    }
  }, [filePreview])

  const set = (name) => (e) => {
    setForm((f) => ({ ...f, [name]: e.target.value }))
    setErrors((er) => ({ ...er, [name]: undefined }))
  }

  const setDate = (value) => {
    setForm((f) => ({ ...f, date: value }))
    setErrors((er) => ({ ...er, date: undefined }))
  }

  const setSchedule = (changes) => {
    setForm((f) => ({ ...f, ...changes }))
    setErrors((er) => ({ ...er, publishAt: undefined }))
  }

  const pickFile = (f) => {
    if (!IMAGE_TYPES.includes(f.type)) {
      setErrors((er) => ({ ...er, file: 'Подходят только PNG, JPG и WEBP' }))
      return
    }
    if (f.size > MAX_IMAGE_MB * 1024 * 1024) {
      setErrors((er) => ({ ...er, file: `Файл больше ${MAX_IMAGE_MB} МБ` }))
      return
    }
    setErrors((er) => ({ ...er, file: undefined }))
    setFilePreview(URL.createObjectURL(f))
    setFile(f)
  }

  const existingImage = card?.images?.[0] || card?.person_details?.photo || card?.media_details?.asset || null
  const hasImage = Boolean(file || existingImage)
  const previewUrl = filePreview || existingImage?.url || ''

  const availableTypes = card && !typeOptions.some((item) => item.code === card.type)
    ? [...typeOptions, { code: card.type, label: TYPE_NAMES[card.type] || card.type }]
    : typeOptions

  const { scheduled, publishDate, publishTime } = form
  const publishDateTime = publishDate && publishTime ? `${publishDate}T${publishTime}` : ''
  const scheduleErrorId = errors.publishAt ? 'card-publish-error' : undefined

  const validate = (publishAt) => {
    const er = {}
    if (!form.school) er.school = 'Выберите подразделение'
    if (!form.type) er.type = 'Выберите тип'
    if (!form.title.trim()) er.title = 'Введите заголовок'
    if (form.type !== 'CUSTOM' && !form.content.trim()) er.content = 'Введите текст карточки'
    if (form.type === 'EVENT') {
      if (!form.date) er.date = 'Укажите дату'
      if (form.endDate && form.date && form.endDate < form.date) er.endDate = 'Дата окончания должна быть не раньше даты начала'
      if (form.time.trim() && !parseTime(form.time)) er.time = 'Формат: 10:00 - 14:00'
    }
    if (form.type === 'STATISTIC') {
      if (form.value === '' || Number.isNaN(Number(form.value))) er.value = 'Введите число'
    }
    if (form.type === 'PERSON' && !form.personName.trim()) er.personName = 'Введите имя человека'
    if (form.type === 'MEDIA' && form.mediaUrl.trim() && !/^https?:\/\/\S+$/i.test(form.mediaUrl.trim())) er.mediaUrl = 'Ссылка должна начинаться с http:// или https://'
    if (form.type === 'MEDIA' && !form.mediaUrl.trim() && !file && !existingImage) er.mediaUrl = 'Добавьте ссылку на медиа или загрузите изображение'
    if (form.type === 'QR') {
      const error = qrUrlError(form.qrTargetUrl.trim())
      if (error) er.qrTargetUrl = error
    }
    if (form.type === 'CUSTOM') {
      const doc = readDocument(form.customPayload, customFiles)
      if (!doc) er.customPayload = 'Проверьте формат документа и адреса ссылок'
      else if (!doc.content.some(node => node.type === 'image' || node.content?.length)) er.customPayload = 'Добавьте текст или изображение'
    }
    if (form.source.trim() && !/^https?:\/\/\S+$/i.test(form.source.trim())) er.source = 'Ссылка должна начинаться с http:// или https://'
    if (scheduled) {
      if (!Number.isFinite(publishAt) || toLocalDateTime(publishAt) !== publishDateTime) {
        er.publishAt = 'Укажите дату и время публикации'
      } else if (publishAt <= Date.now()) {
        er.publishAt = 'Выберите дату и время в будущем'
      }
    }
    setErrors(er)
    return Object.keys(er).length === 0
  }

  // Тело запроса POST / PUT /admin/cards
  const buildBody = (publishedAt, publishAt = null) => {
    const source = form.source.trim()
    const extraSources = card?.sources?.slice(1).map((s) => ({ title: s.title, url: s.url })) ?? []
    const body = {
      type: form.type,
      school_id: form.school === 'tpu' ? null : Number(form.school),
      title: form.title.trim(),
      content: form.type === 'CUSTOM' ? form.customPayload : form.content,
      content_format: form.type === 'CUSTOM' ? 'JSON' : (card?.content_format || 'PLAIN'),
      // «Сохранить и опубликовать»: у новой карточки дата публикации — сейчас
      published_at: publishedAt,
      publish_at: publishAt,
      tags: card?.tags ?? [],
      // PUT заменяет карточку целиком, поэтому картинки и источники отправляем снова
      image_ids: file ? [] : (card?.images ?? []).map((i) => i.id),
      sources: [],
    }

    if (form.type === 'EVENT') {
      const t = form.time.trim() ? parseTime(form.time) : null
      const details = {
        start_date: form.date,
        end_date: form.endDate || null,
        start_time: t?.start ?? null,
        end_time: t?.end ?? null,
        location: form.place.trim() || null,
        details_url: source || null,
      }
      body.event_details = details
      body.eventDetails = details // бэкенд пока читает это поле без snake_case
      body.sources = card?.sources?.map((s) => ({ title: s.title, url: s.url })) ?? []
    } else if (form.type === 'QR') {
      body.sources = card?.sources?.map((s) => ({ title: s.title, url: s.url })) ?? []
    } else {
      if (source) body.sources = [{ title: card?.sources?.[0]?.title ?? null, url: source }, ...extraSources]
      else body.sources = extraSources
    }

    if (form.type === 'STATISTIC') {
      const details = {
        value: Number(form.value),
        unit: form.unit.trim() || null,
        period: form.period.trim() || null,
        source: card?.statistic_details?.source ?? null,
      }
      body.statistic_details = details
      body.statisticDetails = details
    }
    if (form.type === 'PERSON') {
      body.person_details = {
        full_name: form.personName.trim(),
        photo_asset_id: card?.person_details?.photo?.id || null,
        bio: form.content,
        achievements: form.achievements.trim() || null,
      }
    }
    if (form.type === 'MEDIA') {
      body.media_details = {
        media_type: form.mediaType,
        asset_id: card?.media_details?.asset?.id || null,
        external_url: form.mediaUrl.trim() || null,
        caption: form.title.trim().slice(0, 255),
        description: form.content,
        source: source || null,
      }
    }
    if (form.type === 'QR') {
      body.qr_details = {
        target_url: form.qrTargetUrl.trim(),
        caption: card?.qr_details?.caption ?? null,
        source: card?.qr_details?.source ?? null,
      }
    }
    if (form.type === 'CUSTOM') {
      body.custom_details = { payload: form.customPayload }
    }
    return body
  }

  function previewCard() {
    const body = buildBody(null)
    const preview = toCard({ ...body, video_url: card?.video_url, images: filePreview ? [{ url: filePreview }] : card?.images })
    preview.title ||= 'Без заголовка'
    if (!webUrl(preview.sourceUrl)) preview.sourceUrl = null
    if (!webUrl(preview.linkUrl)) preview.linkUrl = null
    if (form.type === 'STATISTIC' && (!form.value.trim() || !Number.isFinite(Number(form.value)))) preview.value = null
    return preview
  }

  const onSubmit = async (e) => {
    e.preventDefault()
    setServerError('')
    const savedSchedule = card?.publish_at && toLocalDateTime(card.publish_at) === publishDateTime ? card.publish_at : null
    const publishTimestamp = scheduled ? Date.parse(savedSchedule ?? publishDateTime) : null
    if (!validate(publishTimestamp)) return

    setSaving(true)
    const publishedAt = card?.published_at || new Date().toISOString()
    const publishAt = scheduled
      ? savedSchedule ?? new Date(publishTimestamp).toISOString()
      : (card?.published_at && Date.parse(card.publish_at) <= Date.now() ? card.publish_at : null)
    const body = buildBody(publishedAt, publishAt)
    let saved = null
    let imageUploaded = false
    try {
      if (form.type === 'CUSTOM') {
        await saveCustom(body, saveSession.current, customFiles, card?.images ?? [])
        navigate(cardsList)
        return
      }
      saved = isNew ? await createCard(body) : await updateCard(id, body)
      if (file) {
        const uploaded = await uploadCardImage(saved.id, file)
        imageUploaded = true
        if (form.type === 'PERSON' || (form.type === 'MEDIA' && form.mediaType === 'PHOTO')) {
          if (form.type === 'PERSON') body.person_details.photo_asset_id = uploaded.id
          else body.media_details.asset_id = uploaded.id
          saved = await updateCard(saved.id, body)
        }
      }
      navigate(cardsList)
    } catch (err) {
      if (saved && file && !imageUploaded) {
        // сама карточка сохранилась, не загрузилась только картинка
        const saveError = `Карточка сохранена, но картинку загрузить не удалось: ${err.message}`
        setServerError(saveError)
        if (isNew) navigate({ pathname: `/admin/cards/${saved.id}`, search: location.search }, { replace: true, state: { card: saved, saveError } })
      } else if (saved && imageUploaded) {
        const saveError = `Карточка и изображение сохранены, но не удалось завершить привязку: ${err.message}`
        setServerError(saveError)
        if (isNew) navigate({ pathname: `/admin/cards/${saved.id}`, search: location.search }, { replace: true, state: { card: saved, saveError } })
      } else if (err.status === 409) {
        setServerError('Такая карточка уже существует. Измените заголовок и попробуйте сохранить ещё раз.')
      } else {
        const fields = err.fields?.length ? ` (${err.fields.map((f) => `${f.field}: ${f.message}`).join('; ')})` : ''
        setServerError(`${err.message}${fields}`)
      }
      setSaving(false)
    }
  }

  const onDelete = async () => {
    if (!card) return
    setSaving(true)
    try {
      await deleteCard(id)
      navigate(cardsList)
    } catch (err) {
      setServerError(`Не удалось удалить: ${err.message}`)
      setSaving(false)
    }
  }

  if (loadStatus === 'loading') return <div className="admin-state">Загружаем карточку…</div>
  if (loadStatus === 'error') {
    return (
      <div className="admin-state">
        <p>{loadError}</p>
        <Link to={cardsList} className="btn btn--outline">К списку</Link>
      </div>
    )
  }

  return (
    <div className="admin-page">
      <div className="admin-title-row">
        <Link to={cardsList} className="btn btn--outline admin-title-row__back" aria-label="Назад к списку карточек" title="Назад к списку карточек">
          <ArrowLeft size={20} />
        </Link>
        <h1 className="admin-title">
          <span className="admin-title__prefix">Админ-панель: </span>
          {isNew ? 'Создание новой карточки' : 'Редактирование'}
        </h1>
      </div>

      <form className="form" onSubmit={onSubmit} noValidate>
        <fieldset className="panel form__fields" disabled={saving}>
          <Field label="Привязка к школе / категории" required error={errors.school}>
            <div className="field__select">
              <select value={form.school} onChange={set('school')} className={form.school ? '' : 'is-empty'}>
                <option value="">{isMobile ? 'Выберите подразделение...' : 'Выберите подразделение (например, О ТПУ, ИШИТР, ИШЭ...)'}</option>
                <option value="tpu">О ТПУ</option>
                {schools.map((s) => (
                  <option key={s.id} value={s.id}>{s.shortName} - {s.name}</option>
                ))}
              </select>
              <ChevronDown />
            </div>
          </Field>

          <Field label="Тип заголовка" required error={errors.type}>
            <div className="field__select">
              <select value={form.type} onChange={set('type')} className={form.type ? '' : 'is-empty'}>
                <option value="">{isMobile ? 'Выберите тип...' : 'Выберите тип карточки'}</option>
                {availableTypes.map(({ code, label }) => (
                  <option key={code} value={code}>{code === 'CUSTOM' ? 'Свободная карточка' : label}</option>
                ))}
              </select>
              <ChevronDown />
            </div>
          </Field>

          <Field label="Заголовок" required error={errors.title}>
            <input type="text" maxLength={1024} placeholder="Введите короткий и емкий заголовок" value={form.title} onChange={set('title')} />
          </Field>

          {form.type !== 'CUSTOM' && (
            <Field label="Основной текст" required error={errors.content}>
              <textarea rows={5} placeholder="Основной текст, который будет отображаться на карточке..." value={form.content} onChange={set('content')} />
            </Field>
          )}

          {form.type !== 'CUSTOM' && <Media className="media--inline" previewUrl={previewUrl} hasImage={hasImage} onPick={pickFile} error={errors.file} />}

          {form.type === 'STATISTIC' && (
            <>
              <Field label="Значение" required error={errors.value}>
                <input type="text" inputMode="decimal" placeholder="Например, 13500" value={form.value} onChange={set('value')} />
              </Field>
              <div className="field-row">
                <Field label="Единица измерения">
                  <input type="text" placeholder="человек" value={form.unit} onChange={set('unit')} />
                </Field>
                <Field label="Период">
                  <input type="text" placeholder="2024/2025" value={form.period} onChange={set('period')} />
                </Field>
              </div>
            </>
          )}

          {form.type === 'PERSON' && (
            <>
              <Field label="Имя человека" required error={errors.personName}>
                <input type="text" maxLength={255} placeholder="Имя и фамилия" value={form.personName} onChange={set('personName')} />
              </Field>
              <Field label="Достижения">
                <textarea rows={3} placeholder="Основные достижения" value={form.achievements} onChange={set('achievements')} />
              </Field>
            </>
          )}

          {form.type === 'MEDIA' && (
            <>
              <Field label="Вид медиа" required>
                <div className="field__select">
                  <select value={form.mediaType} onChange={set('mediaType')}>
                    <option value="PHOTO">Фотография</option>
                    <option value="VIDEO">Видео</option>
                  </select>
                  <ChevronDown />
                </div>
              </Field>
              <Field label="Ссылка на медиа" error={errors.mediaUrl}>
                <input type="url" placeholder="https://..." value={form.mediaUrl} onChange={set('mediaUrl')} />
              </Field>
            </>
          )}

          {form.type === 'QR' && (
            <Field label="Целевая ссылка QR-кода" required error={errors.qrTargetUrl}>
              <input type="url" placeholder="https://..." maxLength={1024} value={form.qrTargetUrl}
                onChange={set('qrTargetUrl')} aria-describedby="qr-url-hint" />
              <small id="qr-url-hint">QR-код появится в предпросмотре после ввода ссылки. Картинку загружать не нужно.</small>
            </Field>
          )}

          {form.type === 'CUSTOM' && (
            <>
              <Suspense fallback={<p>Загрузка редактора…</p>}><CustomEditor payload={form.customPayload} files={customFiles} card={previewCard()} disabled={saving} validationError={errors.customPayload}
                onChange={customPayload => {
                  setForm(f => ({ ...f, customPayload }))
                  if (errors.customPayload) setErrors(previous => ({ ...previous, customPayload: undefined }))
                }} /></Suspense>
            </>
          )}

          {form.type !== 'QR' && (
            <Field label={form.type === 'EVENT' ? 'Ссылка на регистрацию / подробности' : 'Источник'} error={errors.source}>
              <input type="url" placeholder="Вставьте ссылку" value={form.source} onChange={set('source')} />
            </Field>
          )}

          {form.type === 'EVENT' && (
            <>
              <div className="field-row">
                <Field label="Дата начала" required error={errors.date}>
                  <CalendarDatePicker value={form.date} onChange={setDate} hasError={Boolean(errors.date)} />
                </Field>
                <Field label="Дата окончания" error={errors.endDate}>
                  <CalendarDatePicker value={form.endDate} onChange={(value) => {
                    setForm((f) => ({ ...f, endDate: value }))
                    setErrors((er) => ({ ...er, endDate: undefined }))
                  }} hasError={Boolean(errors.endDate)} />
                </Field>
              </div>
              <div className="field-row">
                <Field label="Время" error={errors.time}>
                  <input type="text" placeholder="00:00 - 23:59" value={form.time} onChange={set('time')} />
                </Field>
              </div>
              <Field label="Место проведения">
                <input type="text" placeholder="Главный корпус, ауд. 227" value={form.place} onChange={set('place')} />
              </Field>
            </>
          )}
          {form.type && form.type !== 'CUSTOM' && <CardPreview card={previewCard()} />}
        </fieldset>

        <div className="form__side">
          {form.type !== 'CUSTOM' && <Media className="media--side" previewUrl={previewUrl} hasImage={hasImage} onPick={pickFile} error={errors.file} />}

          <section className="panel publish">
            <h2 className="panel__title">Публикация</h2>
            <fieldset className="publish__schedule" disabled={saving}>
              <label className="publish__checkbox">
                <input type="checkbox" checked={scheduled} onChange={(event) => setSchedule({ scheduled: event.target.checked })} />
                Публикация по расписанию
              </label>
              {scheduled && (
                <>
                  <div className="field-row">
                    <Field htmlFor="card-publish-date" label="Дата публикации" required>
                      <CalendarDatePicker id="card-publish-date" value={publishDate} onChange={(value) => setSchedule({ publishDate: value })}
                        hasError={Boolean(errors.publishAt)} describedBy={scheduleErrorId} />
                    </Field>
                    <Field htmlFor="card-publish-time" label="Время публикации" required className={errors.publishAt ? 'field--error' : ''}>
                      <input type="time" id="card-publish-time" value={publishTime} onChange={(event) => setSchedule({ publishTime: event.target.value })}
                        aria-invalid={Boolean(errors.publishAt)} aria-describedby={scheduleErrorId} />
                    </Field>
                  </div>
                  {errors.publishAt && <p className="field__error" id={scheduleErrorId} role="alert">{errors.publishAt}</p>}
                </>
              )}
            </fieldset>
            {serverError && <div className="notice notice--error" role="alert">{serverError}</div>}
            <button type="submit" className="btn btn--green btn--block btn--lg" disabled={saving}>
              {saving ? 'Сохраняем…' : scheduled ? 'Сохранить расписание' : 'Сохранить и опубликовать'}
            </button>
            <div className={`publish__row${isNew ? '' : ' publish__row--two'}`}>
              {isNew ? (
                <Link to={cardsList} className="btn btn--danger btn--block">Отменить</Link>
              ) : (
                <>
                  <Link to={cardsList} className="btn btn--outline btn--block">Отменить</Link>
                  <button type="button" className="btn btn--danger btn--block" onClick={() => setDeleteConfirmOpen(true)} disabled={saving}>Удалить</button>
                </>
              )}
            </div>
          </section>
          {!isNew && <CardHistory cardId={id} />}
        </div>
      </form>
      <ConfirmDialog
        open={deleteConfirmOpen}
        title="Подтвердите удаление карточки"
        message={`Карточка «${card?.title ?? ''}» будет удалена без возможности восстановления.`}
        loading={saving}
        onCancel={() => setDeleteConfirmOpen(false)}
        onConfirm={onDelete}
      />
    </div>
  )
}

export default AdminCardFormPage
