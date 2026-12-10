import { useState } from 'react'
import DesktopPreview from './DesktopPreview'
import PreviewSheet from './PreviewSheet'

export default function CardPreview({ card }) {
  const [mobile, setMobile] = useState(false)
  const isEvent = card.type === 'EVENT'
  return (
    <section aria-label="Предпросмотр карточки">
      <div className="custom-head">
        <h2>Предпросмотр</h2>
        <div className="custom-tabs">
          {isEvent ? (
            <button type="button" aria-pressed={!mobile} onClick={() => setMobile(false)}>Десктоп</button>
          ) : (
            <DesktopPreview card={card} onOpen={() => setMobile(false)} />
          )}
          <button type="button" aria-pressed={mobile} onClick={() => setMobile(true)}>Телефон</button>
        </div>
      </div>
      <PreviewSheet mobile={mobile} card={card} />
    </section>
  )
}
