import CustomDocument from '../custom/CustomDocument'
import CardQr from './CardQr'
import CardVideo from './CardVideo'
import { Link } from 'react-router-dom'
import { ArrowUpRight } from './Icons'

const LABELS = {
  FACT: 'Факт',
  HISTORY: 'История',
  STORY: 'История',
  EVENT: 'Мероприятие',
  STATISTIC: 'Статистика',
  PERSON: 'Персона',
  MEDIA: 'Медиа',
  QR: 'QR-код',
  CUSTOM: 'Свободная карточка',
}

function ExtLink({ href, children }) {
  return (
    <a className="card__link" href={href} target="_blank" rel="noreferrer">
      {children} <ArrowUpRight />
    </a>
  )
}

function Card({ card }) {
  const label = LABELS[card.type] || card.type || ''
  const video = <CardVideo url={card.videoUrl} title={card.title} poster={card.imageUrl} />

  if (card.type === 'CUSTOM') return <article className="card card--custom">
    <h2 className="card__title">{card.title}</h2>
    <CustomDocument payload={card.customPayload} />
    {card.imageUrl && <img className="card-cover-inline" src={card.imageUrl} alt="" />}
    {video}
    {card.sourceUrl && <ExtLink href={card.sourceUrl}>Источник</ExtLink>}
  </article>

  if (card.type === 'STATISTIC') {
    return (
      <div className="card card--stat">
        <div className="card__label">{label}</div>
        <h2 className="card__title">{card.title}</h2>
        <div className="stat">
          <div className="stat__value">{card.value}</div>
          <div className="stat__label">{card.label}</div>
        </div>
        {card.imageUrl && <img className="card-cover-inline" src={card.imageUrl} alt="" />}
        {video}
        {card.sourceUrl && <ExtLink href={card.sourceUrl}>Источник</ExtLink>}
      </div>
    )
  }

  if (card.type === 'EVENT') {
    return (
      <div className="card card--event">
        {card.imageUrl && <div className="card__mobile-img"><img src={card.imageUrl} alt="" /></div>}
        <div className="card__body">
          <div className="card__label">{label}</div>
          <h2 className="card__title">{card.title}</h2>
          <div className="event__content">
            <div className="event__main">
              <p className="card__text">{card.text}</p>
              <ul className="event__info">
                {card.date && <li>{card.date}</li>}
                {card.time && <li>{card.time}</li>}
                {card.place && <li>{card.place}</li>}
              </ul>
            </div>
            {card.imageUrl && <div className="event__img"><img src={card.imageUrl} alt="" /></div>}
          </div>
          {video}
          {card.linkUrl && <ExtLink href={card.linkUrl}>Подробнее</ExtLink>}
        </div>
      </div>
    )
  }

  // FACT и HISTORY: текст слева, картинка справа (на телефоне сверху)
  return (
    <div className="card card--media">
      {card.imageUrl && <div className="card__mobile-img"><img src={card.imageUrl} alt="" /></div>}
      <div className="card__body">
        <div className="card__label">{label}</div>
        <h2 className="card__title">{card.title}</h2>
        <p className="card__text">{card.text}</p>
        {video}
        {card.qrTargetUrl && <CardQr url={card.qrTargetUrl} />}
        {card.sourceUrl && <ExtLink href={card.sourceUrl}>Источник</ExtLink>}
      </div>
      {card.imageUrl && <div className="card__side"><img src={card.imageUrl} alt="" /></div>}
    </div>
  )
}

export function FinishCard() {
  return (
    <div className="card card--finish">
      <h2 className="finish__title">Спасибо за просмотр</h2>
      <Link className="finish__link" to="/">Вернуться на главную</Link>
    </div>
  )
}

export default Card
