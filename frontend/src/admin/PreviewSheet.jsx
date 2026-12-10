import { useLayoutEffect, useRef, useState } from 'react'
import PublishedCard from '../components/PublishedCard'
import '../pages/category.css'

export default function PreviewSheet({ mobile, card, files }) {
  const host = useRef(null)
  const [available, setAvailable] = useState(0)
  useLayoutEffect(() => {
    const observer = new ResizeObserver(([entry]) => setAvailable(entry.contentRect.width))
    observer.observe(host.current)
    return () => observer.disconnect()
  }, [])
  // Ширина карточки в публичной ленте при экранах 1440 и 390 px.
  const width = mobile ? 358 : card.type === 'EVENT' ? 301.5 : 1132
  const zoom = available ? Math.min(1, available / width) : 1
  return <div className="published-preview" ref={host}>
    <div className={'published-preview__page' + (mobile ? ' published-preview__page--phone' : '')}
      style={{ width, zoom }}>
      <PublishedCard card={card} files={files} />
    </div>
  </div>
}
