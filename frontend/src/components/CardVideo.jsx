import { useEffect, useRef, useState } from 'react'

function embedUrl(url) {
  const { hostname, pathname, searchParams } = url
  if (hostname === 'rutube.ru' || hostname === 'www.rutube.ru') {
    const id = /^\/(?:video|shorts|play\/embed)\/([a-f0-9]{32})\/?$/i.exec(pathname)?.[1]
    if (id) {
      const embed = new URL(`https://rutube.ru/play/embed/${id}/`)
      const access = searchParams.get('p')
      if (access) embed.searchParams.set('p', access)
      return embed.href
    }
  }
  if (['www.youtube.com', 'youtube.com', 'm.youtube.com', 'youtu.be', 'www.youtube-nocookie.com'].includes(hostname)) {
    const id = pathname === '/watch' ? searchParams.get('v')
      : pathname.match(hostname === 'youtu.be' ? /^\/([^/]+)\/?$/ : /^\/(?:embed|shorts)\/([^/]+)\/?$/)?.[1]
    if (/^[\w-]{11}$/.test(id ?? '')) return `https://www.youtube-nocookie.com/embed/${id}`
  }
  if (['vkvideo.ru', 'vk.com'].includes(hostname)) {
    const match = /^\/video(-?\d+)_(\d+)\/?$/.exec(pathname)
    if (match) return `https://vkvideo.ru/video_ext.php?oid=${match[1]}&id=${match[2]}`
    if (pathname === '/video_ext.php' && /^-?\d+$/.test(searchParams.get('oid') ?? '')
      && /^\d+$/.test(searchParams.get('id') ?? '')) {
      const params = new URLSearchParams({ oid: searchParams.get('oid'), id: searchParams.get('id') })
      if (searchParams.has('hash')) params.set('hash', searchParams.get('hash'))
      return `https://vkvideo.ru/video_ext.php?${params}`
    }
  }
  return null
}

export default function CardVideo({ url, title, poster, cover = false, caption }) {
  const [opened, setOpened] = useState(false)
  const player = useRef(null)
  useEffect(() => {
    if (opened) player.current?.focus()
  }, [opened])
  if (!url) return null
  const parsed = new URL(url)
  const embed = embedUrl(parsed)
  const direct = /\.(mp4|webm|ogv)$/i.test(parsed.pathname)
  if (cover && !opened) {
    const preview = <>
      {poster && <img className="card-video-cover__poster" src={poster} alt="" />}
      <span className="card-video-cover__label">Видео</span>
      <span className="card-video-cover__play" aria-hidden="true">▶</span>
      <span className="card-video-cover__caption">{caption || title}</span>
    </>
    const label = `Смотреть видео: ${title}`
    return embed || direct
      ? <button type="button" className="card-video-cover" onClick={() => setOpened(true)} aria-label={label}>{preview}</button>
      : <a className="card-video-cover" href={url} target="_blank" rel="noreferrer" aria-label={label}>{preview}</a>
  }
  const playerUrl = embed && new URL(embed)
  if (playerUrl && opened) playerUrl.searchParams.set('autoplay', '1')
  return <div className="card-video" ref={player} tabIndex={opened ? -1 : undefined}>
    {playerUrl && <iframe src={playerUrl.href} title={`Видео: ${title}`} loading="lazy"
      allow="autoplay; encrypted-media; picture-in-picture; fullscreen" allowFullScreen />}
    {!embed && direct &&
      <video src={url} controls playsInline autoPlay={opened} preload="none" poster={poster || undefined} aria-label={`Видео: ${title}`} />}
    <a href={url} target="_blank" rel="noreferrer">Открыть видео</a>
  </div>
}
