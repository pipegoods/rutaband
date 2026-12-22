import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'

const source = readFileSync(new URL('../src/pages/screen/frames.js', import.meta.url), 'utf8')
const { decode, createAssembler } = await import('data:text/javascript,' + encodeURIComponent(source))

test('decodifica cualquier longitud y corte', () => {
  for (const size of [1, 2, 3, 4, 255, 9001]) {
    const bytes = Uint8Array.from({ length: size }, (_, i) => (i * 73) & 255)
    const parts = Buffer.from(bytes).toString('base64').match(/.{1,6000}/g)
    assert.deepEqual(decode(parts), bytes)
  }
})

test('une trozos desordenados y descarta la imagen a medias', () => {
  const push = createAssembler()
  assert.equal(push({ id: 1, i: 0, n: 2, d: 'AAAA' }), null)
  assert.equal(push({ id: 2, i: 1, n: 2, d: 'AgMA' }), null)
  assert.deepEqual([...push({ id: 2, i: 0, n: 2, d: 'AAEC' })], [0, 1, 2, 2, 3, 0])
})

test('ignora mensajes inválidos', () => {
  const push = createAssembler()
  assert.equal(push({ id: 1, i: 0, n: 1000, d: 'AAAA' }), null)
  assert.equal(push({ id: 1, i: 0, n: 1 }), null)
  assert.equal(push({ id: 1, i: 0, n: 1, d: '****' }), null)
})
