import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { mkdtemp, rm, rmdir, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { Client } from '@modelcontextprotocol/sdk/client/index.js'
import { StdioClientTransport } from '@modelcontextprotocol/sdk/client/stdio.js'

const site = new URL(process.argv[2] ?? 'http://localhost:8080')
assert.ok(['localhost', '127.0.0.1', '[::1]'].includes(site.hostname), 'Use a local test instance')
const token = process.env.CODEX_DRAFT_TEST_TOKEN
const mediaToken = process.env.CODEX_MEDIA_TEST_TOKEN
assert.match(token, /^[A-Za-z0-9_-]{43}$/)
assert.match(mediaToken, /^[A-Za-z0-9_-]{43}$/)
const folder = await mkdtemp(join(tmpdir(), 'welcome-tpu-mcp-'))
const tokenFile = join(folder, 'draft.token')
const mediaTokenFile = join(folder, 'media.token')
const photo = join(folder, 'photo.png')
const client = new Client({ name: 'draft-integration-test', version: '1.0.0' })

const card = {
  type: 'EVENT', title: `MCP draft test ${randomUUID()}`, content: 'Тест MCP',
  sources: [{ url: 'https://tpu.ru/' }], eventDetails: { start_date: '2099-12-01' },
}
const bearer = `Bearer ${token}`
const draftPath = '/api/v1/integrations/codex/card-drafts'
const now = new Date().toISOString()

function send(path, body, authorization) {
  const headers = { 'Content-Type': 'application/json' }
  if (authorization) headers.Authorization = authorization
  return fetch(new URL(path, site), { method: 'POST', headers, body: JSON.stringify(body) })
}

try {
  assert.equal((await send(draftPath, card)).status, 401)
  assert.equal((await send(draftPath, card, `Bearer ${'x'.repeat(43)}`)).status, 401)
  assert.equal((await send('/api/v1/admin/cards', card, bearer)).status, 401)
  assert.equal((await send(draftPath, { ...card, published_at: now }, bearer)).status, 400)
  assert.equal((await send(draftPath, { ...card, publish_at: now }, bearer)).status, 400)

  await writeFile(tokenFile, token, { mode: 0o600 })
  await writeFile(mediaTokenFile, mediaToken, { mode: 0o600 })
  await writeFile(photo, Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAACklEQVR4nGNgAAIAAAUAAen63NgAAAAASUVORK5CYII=', 'base64'))
  await client.connect(new StdioClientTransport({
    command: process.execPath,
    args: [fileURLToPath(new URL('./server.mjs', import.meta.url)), site.href],
    env: {
      WELCOME_TPU_DRAFT_TOKEN_FILE: tokenFile,
      WELCOME_TPU_MEDIA_TOKEN_FILE: mediaTokenFile,
      WELCOME_TPU_MEDIA_DIRECTORY: folder,
    },
  }))
  assert.deepEqual((await client.listTools()).tools.map(({ name }) => name).sort(), ['attach_card_media', 'create_card_draft'])
  const result = await client.callTool({ name: 'create_card_draft', arguments: card })
  assert.ok(!result.isError, JSON.stringify(result.content))
  assert.equal(result.structuredContent.status, 'draft')
  const id = result.structuredContent.id
  assert.match(id, /^[0-9a-f-]{36}$/)
  assert.equal((await fetch(new URL(`/api/v1/cards/${id}`, site))).status, 404)
  assert.equal((await send(draftPath, card, bearer)).status, 409)
  const video = 'https://rutube.ru/video/d377c34ae959bd8680fa6b35b9d7a9a4/'
  const videoPath = '/api/v1/integrations/codex/card-media/video'
  assert.equal((await send(videoPath, { card_id: id, url: video }, bearer)).status, 401)
  assert.equal((await send(draftPath, card, `Bearer ${mediaToken}`)).status, 401)
  assert.equal((await send(videoPath, { card_id: id, url: 'http://example.org/' }, `Bearer ${mediaToken}`)).status, 400)
  async function attach(card_id, media) {
    const result = await client.callTool({ name: 'attach_card_media', arguments: { card_id, media } })
    assert.ok(!result.isError, JSON.stringify(result.content))
    return result.structuredContent
  }
  await attach(id, { type: 'video', url: video })
  assert.equal((await fetch(new URL(`/api/v1/cards/${id}`, site))).status, 404)

  const listing = await fetch(new URL('/api/v1/cards', site))
  assert.equal(listing.status, 200)
  const before = (await listing.json()).content[0]
  assert.ok(before?.published_at)
  const image = await attach(before.id, { type: 'photo', file: 'photo.png', alt_text: 'Test photo' })
  await attach(before.id, { type: 'video', url: video })
  const response = await fetch(new URL(`/api/v1/cards/${before.id}`, site))
  assert.equal(response.status, 200)
  const after = await response.json()
  assert.equal(after.published_at, before.published_at)
  assert.equal(after.title, before.title)
  assert.equal(after.video_url, video)
  assert.equal(after.images.filter(item => item.id === image.id).length, 1)
  console.log('MCP draft and media permissions, photo and video attachment, and publication preservation passed.')
} finally {
  await client.close()
  await rm(tokenFile, { force: true })
  await rm(mediaTokenFile, { force: true })
  await rm(photo, { force: true })
  await rmdir(folder)
}
