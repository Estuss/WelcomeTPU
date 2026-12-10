import { useState } from 'react'
import DesktopPreview from './DesktopPreview'
import PreviewSheet from './PreviewSheet'

export default function CardPreview({ card }) {
  const [mobile, setMobile] = useState(false)
  return (
    <section aria-label="Предпросмотр карточки">
      <div className="custom-head">
        <h2>Предпросмотр</h2>
        <div className="custom-tabs">
          <button type="button" aria-pressed={!mobile} onClick={() => setMobile(false)}>Десктоп</button>
          <button type="button" aria-pressed={mobile} onClick={() => setMobile(true)}>Телефон</button>
        </div>
      </div>
      <div className="preview-fullscreen">
        {!mobile && <DesktopPreview card={card} />}
      </div>
      <PreviewSheet mobile={mobile} card={card} />
    </section>
  )
}
