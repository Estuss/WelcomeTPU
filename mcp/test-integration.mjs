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
assert.match(token, /^[A-Za-z0-9_-]{43}$/)
const folder = await mkdtemp(join(tmpdir(), 'welcome-tpu-mcp-'))
const tokenFile = join(folder, 'draft.token')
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
  await client.connect(new StdioClientTransport({
    command: process.execPath,
    args: [fileURLToPath(new URL('./server.mjs', import.meta.url)), site.href],
    env: { WELCOME_TPU_DRAFT_TOKEN_FILE: tokenFile },
  }))
  assert.deepEqual((await client.listTools()).tools.map(({ name }) => name), ['create_card_draft'])
  const result = await client.callTool({ name: 'create_card_draft', arguments: card })
  assert.ok(!result.isError, JSON.stringify(result.content))
  assert.equal(result.structuredContent.status, 'draft')
  const id = result.structuredContent.id
  assert.match(id, /^[0-9a-f-]{36}$/)
  assert.equal((await fetch(new URL(`/api/v1/cards/${id}`, site))).status, 404)
  assert.equal((await send(draftPath, card, bearer)).status, 409)
  console.log('MCP draft survives API validation, stays private, and cannot be duplicated or published.')
} finally {
  await client.close()
  await rm(tokenFile, { force: true })
  await rmdir(folder)
}
