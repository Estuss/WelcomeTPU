import { readFile, realpath, stat } from 'node:fs/promises'
import { homedir } from 'node:os'
import { basename, extname, isAbsolute, join, relative, resolve, sep } from 'node:path'
import { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js'
import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js'
import { z } from 'zod'

const site = new URL(process.argv[2] ?? 'https://welcome-tpu.ru')
const loopback = ['localhost', '127.0.0.1', '[::1]'].includes(site.hostname)
if (site.protocol !== 'https:' && !(site.protocol === 'http:' && loopback)) {
  throw new Error('Для WelcomeTPU требуется HTTPS, кроме локального тестирования')
}
const endpoint = new URL('/api/v1/integrations/codex/card-drafts', site)
const tokenFile = process.env.WELCOME_TPU_DRAFT_TOKEN_FILE ?? join(homedir(), '.codex', 'welcome-tpu-drafts.token')
const mediaTokenFile = process.env.WELCOME_TPU_MEDIA_TOKEN_FILE ?? join(homedir(), '.codex', 'welcome-tpu-media.token')
const mediaDirectory = process.env.WELCOME_TPU_MEDIA_DIRECTORY ?? join(homedir(), '.codex', 'welcome-tpu-media')
const imageTypes = { '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg', '.png': 'image/png', '.webp': 'image/webp' }

const url = z.string().max(1024).url().regex(/^https?:\/\//i)
const detailsForType = {
  EVENT: 'eventDetails',
  STATISTIC: 'statisticDetails',
  PERSON: 'person_details',
  MEDIA: 'media_details',
  QR: 'qr_details',
}

const server = new McpServer({ name: 'welcome-tpu', version: '1.0.0' }, {
  instructions: 'Когда пользователь просит создать карточки по ссылкам ТПУ, прочитай материалы по ссылкам. '
    + 'Используй только подтверждённые в источниках сведения и добавь ссылку на каждый использованный материал. '
    + 'Вызывай create_card_draft для каждой новой карточки и сообщай её ID только после успешного ответа. '
    + 'Подбирай school_id по справочнику /api/v1/schools, если карточка относится к конкретной школе.',
})

server.registerTool('create_card_draft', {
  title: 'Создать черновик карточки WelcomeTPU',
  description: 'Сохраняет новую карточку со ссылками на источники. Возвращает ID черновика.',
  annotations: { readOnlyHint: false, destructiveHint: false, openWorldHint: false },
  inputSchema: z.strictObject({
    title: z.string().trim().min(1).max(1024),
    content: z.string().trim().min(1),
    type: z.enum(['FACT', 'STORY', 'EVENT', 'STATISTIC', 'PERSON', 'MEDIA', 'QR']),
    school_id: z.number().int().positive().nullable().optional().describe('ID школы или null для «О ТПУ»'),
    sources: z.array(z.strictObject({ title: z.string().max(255).optional(), url })).min(1).max(20),
    eventDetails: z.strictObject({
      start_date: z.iso.date(), end_date: z.iso.date().optional(),
      start_time: z.iso.time({ precision: 0 }).optional(), end_time: z.iso.time({ precision: 0 }).optional(),
      location: z.string().max(1024).optional(), details_url: url.optional(),
    }).optional(),
    statisticDetails: z.strictObject({
      value: z.number().finite(), unit: z.string().trim().min(1).max(50), period: z.string().max(100).optional(),
    }).optional(),
    person_details: z.strictObject({
      full_name: z.string().trim().min(1).max(255), achievements: z.string().optional(),
    }).optional(),
    media_details: z.strictObject({
      media_type: z.enum(['PHOTO', 'VIDEO']), external_url: url, caption: z.string().max(255).optional(),
    }).optional(),
    qr_details: z.strictObject({ target_url: url, caption: z.string().max(255).optional() }).optional(),
  }),
}, async (input) => {
  const requiredDetails = detailsForType[input.type]
  if (requiredDetails && !input[requiredDetails]) {
    return error(`Для карточки ${input.type} заполните ${requiredDetails}.`)
  }

  let token
  try {
    token = (await readFile(tokenFile, 'utf8')).trim()
  } catch {
    return error('Локальный токен WelcomeTPU не настроен.')
  }
  if (!/^[A-Za-z0-9_-]{43}$/.test(token)) {
    return error('Некорректный формат локального токена WelcomeTPU.')
  }

  try {
    const response = await fetch(endpoint, {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ ...input, content_format: 'PLAIN', published_at: null, publish_at: null }),
      redirect: 'error',
      signal: AbortSignal.timeout(20_000),
    })
    if (response.status === 401) return error('Сервер WelcomeTPU отклонил токен интеграции.')
    if (response.status === 404) return error('API черновиков WelcomeTPU ещё не развёрнут или отключён.')
    if (response.status === 409) return error('Карточка с таким содержимым уже существует.')
    if (response.status !== 201) {
      const problem = await response.json().catch(() => null)
      return error(`WelcomeTPU вернул HTTP ${response.status}${problem?.detail ? `: ${problem.detail}` : '.'}`)
    }
    const card = await response.json()
    if (!card.id || card.published_at != null || card.publish_at != null) {
      return error('Сервер не подтвердил статус черновика. Проверьте карточку в админке.')
    }
    const adminUrl = new URL('/admin', site)
    adminUrl.search = new URLSearchParams({ published: 'false', search: card.title })
    const draft = { id: card.id, title: card.title, status: 'draft', admin_url: adminUrl.href }
    return { content: [{ type: 'text', text: JSON.stringify(draft) }], structuredContent: draft }
  } catch {
    return error('Не удалось подтвердить сохранение. Проверьте список карточек перед повторной отправкой.')
  }
})

function error(text) {
  return { isError: true, content: [{ type: 'text', text }] }
}

server.registerTool('attach_card_media', {
  title: 'Прикрепить медиа к существующей карточке WelcomeTPU',
  description: 'Прикрепляет локальное фото или задаёт ссылку HTTPS на видео по UUID карточки. У карточки одна ссылка на прикреплённое видео.',
  annotations: { readOnlyHint: false, destructiveHint: true, idempotentHint: true, openWorldHint: false },
  inputSchema: z.strictObject({
    card_id: z.uuid(),
    media: z.discriminatedUnion('type', [
      z.strictObject({
        type: z.literal('photo'),
        file: z.string().min(1).describe('Путь внутри папки ~/.codex/welcome-tpu-media или настроенной WELCOME_TPU_MEDIA_DIRECTORY'),
        alt_text: z.string().max(512).optional(),
      }),
      z.strictObject({ type: z.literal('video'), url: url.regex(/^https:\/\//i) }),
    ]),
  }),
}, async ({ card_id, media }) => {
  const token = await readFile(mediaTokenFile, 'utf8').then(value => value.trim()).catch(() => '')
  if (!/^[A-Za-z0-9_-]{43}$/.test(token)) return error('Локальный токен для медиа не настроен.')
  const headers = { Authorization: `Bearer ${token}` }
  let body
  if (media.type === 'photo') {
    try {
      const directory = await realpath(mediaDirectory)
      const path = await realpath(resolve(directory, media.file))
      const location = relative(directory, path)
      const mime = imageTypes[extname(path).toLowerCase()]
      if (!location || isAbsolute(location) || location === '..' || location.startsWith('..' + sep) || !mime) {
        return error('Выберите JPG, PNG или WebP в папке для загрузок MCP.')
      }
      const file = await stat(path)
      if (!file.isFile() || file.size === 0 || file.size > 10 * 1024 * 1024) return error('Размер фото должен быть от 1 байта до 10 МБ.')
      body = new FormData()
      body.set('card_id', card_id)
      body.set('file', new Blob([await readFile(path)], { type: mime }), basename(path))
      if (media.alt_text) body.set('alt_text', media.alt_text)
    } catch {
      return error('Не удалось прочитать файл из папки для загрузок MCP.')
    }
  } else {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify({ card_id, url: media.url })
  }
  try {
    const response = await fetch(new URL(`/api/v1/integrations/codex/card-media/${media.type}`, site), {
      method: 'POST', headers, body, redirect: 'error', signal: AbortSignal.timeout(30_000),
    })
    if (response.status === 401) return error('Сервер отклонил токен для медиа.')
    if (response.status === 404) return error('Карточка не найдена или API для медиа отключён.')
    const result = await response.json().catch(() => null)
    if (!response.ok || !result) return error(result?.detail || `WelcomeTPU вернул HTTP ${response.status}.`)
    const attached = { card_id, type: media.type, ...result }
    return { content: [{ type: 'text', text: JSON.stringify(attached) }], structuredContent: attached }
  } catch {
    return error('Сервер не подтвердил прикрепление медиа. Проверьте карточку перед повтором.')
  }
})

await server.connect(new StdioServerTransport())
