import { createCard, updateCard, uploadCardImage } from '../api/admin'
import { emptyPayload, readDocument, documentText } from './model'

// Временные URL принадлежат только этой форме. На сервер уходят URL загруженных файлов.
export async function saveCustom(body, session, files, existingImages) {
  const doc = readDocument(body.custom_details.payload, files)
  if (!doc) throw new Error('Проверьте содержимое карточки')
  const known = new Map([...existingImages, ...session.uploads.values()].map(item => [item.id, item]))
  const pictures = []
  function collect(node) {
    if (node.type === 'image') pictures.push(node)
    node.content?.forEach(collect)
  }
  collect(doc)
  const pending = pictures.filter(node => files.has(node.attrs.src))
  if (pending.length && !session.id) {
    const draft = await createCard({ ...body, published_at: null, publish_at: null, content: body.title, custom_details: { payload: emptyPayload } })
    session.id = draft.id
  }
  const ids = new Set(existingImages.map(item => item.id))
  for (const node of pending) {
    const { file } = files.get(node.attrs.src)
    const hash = await crypto.subtle.digest('SHA-256', await file.arrayBuffer())
    const id = Array.from(new Uint8Array(hash), byte => byte.toString(16).padStart(2,'0')).join('')
    const asset = known.get(id) || await uploadCardImage(session.id, file)
    known.set(id, asset)
    session.uploads.set(id, asset)
    node.attrs.src = asset.url
    ids.add(asset.id)
  }
  const data = { ...body, image_ids: [...ids], content: documentText(doc) || body.title, custom_details: { payload: JSON.stringify(doc) } }
  return session.id ? updateCard(session.id, data) : createCard(data)
}
