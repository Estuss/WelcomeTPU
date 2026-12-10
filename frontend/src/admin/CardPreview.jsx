import { useState } from 'react'
import { webUrl } from '../custom/model'
import { TYPE_NAMES } from './format'
import PreviewSheet from './PreviewSheet'

const eventDate = new Intl.DateTimeFormat('ru-RU', { dateStyle: 'long', timeZone: 'UTC' })

function PreviewLink({ url, children }) {
  return webUrl(url?.trim()) && <p><a href={url.trim()} target="_blank" rel="noreferrer">{children}</a></p>
}

export default function CardPreview({ form, image }) {
  const [mobile, setMobile] = useState(false)
  const { type } = form
  const isMedia = type === 'MEDIA'
  const photo = image || (isMedia && form.mediaType === 'PHOTO' && webUrl(form.mediaUrl) ? form.mediaUrl : '')
  const date = type === 'EVENT' && form.date ? new Date(form.date) : null
  return (
    <section aria-label="Предпросмотр карточки">
      <div className="custom-head">
        <h2>Предпросмотр</h2>
        <div className="custom-tabs">
          <button type="button" aria-pressed={!mobile} onClick={() => setMobile(false)}>Десктоп</button>
          <button type="button" aria-pressed={mobile} onClick={() => setMobile(true)}>Телефон</button>
        </div>
      </div>
      <PreviewSheet mobile={mobile} label={TYPE_NAMES[type] || type} title={form.title}>
        <div className="custom-doc standard-preview">
          {type === 'PERSON' && form.personName && <p><strong>{form.personName}</strong></p>}
          {type === 'EVENT' && <>
            <p>{[date && Number.isFinite(date.getTime()) && eventDate.format(date), form.time].filter(Boolean).join(' · ')}</p>
            {form.place && <p>{form.place}</p>}
          </>}
          {type === 'STATISTIC' && <>
            {form.value && <strong className="standard-preview__number">{form.value}</strong>}
            <p>{[form.unit, form.period].filter(Boolean).join(' · ')}</p>
          </>}
          {form.content && <p>{form.content}</p>}
          {photo && <img src={photo} alt="" />}
          {type === 'PERSON' && form.achievements && <p>{form.achievements}</p>}
          {isMedia && <PreviewLink url={form.mediaUrl}>{form.mediaType === 'VIDEO' ? 'Открыть видео' : 'Открыть фотографию'}</PreviewLink>}
          {type === 'QR' && <><p>{form.qrCaption}</p><PreviewLink url={form.qrTargetUrl}>{form.qrTargetUrl}</PreviewLink></>}
          <PreviewLink url={form.source}>{type === 'EVENT' ? 'Перейти к мероприятию' : 'Источник'}</PreviewLink>
        </div>
      </PreviewSheet>
    </section>
  )
}
