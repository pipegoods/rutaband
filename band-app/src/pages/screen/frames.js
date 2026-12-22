const ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/'
const MAX_CHUNKS = 64
const codes = {}
for (let i = 0; i < ALPHABET.length; i++) codes[ALPHABET.charCodeAt(i)] = i

// Decodifica por trozos para no duplicar la cadena completa en la poca memoria de la pulsera.
export function decode(parts) {
  let length = 0
  for (let i = 0; i < parts.length; i++) length += parts[i].length
  const bytes = new Uint8Array(Math.floor(length * 3 / 4))
  let value = 0
  let bits = 0
  let size = 0
  for (let i = 0; i < parts.length; i++) {
    for (let j = 0; j < parts[i].length; j++) {
      const c = parts[i].charCodeAt(j)
      if (c === 61) continue
      if (codes[c] === undefined) return null
      value = ((value << 6) | codes[c]) & 0xffffff
      bits += 6
      if (bits >= 8) {
        bits -= 8
        bytes[size++] = value >>> bits
      }
    }
  }
  return size ? bytes.subarray(0, size) : null
}

// Une los trozos de una imagen. Una imagen nueva descarta la que estuviera a medias.
export function createAssembler() {
  let frame = null
  return function push(msg) {
    if (typeof msg.d !== 'string' || !(msg.n >= 1 && msg.n <= MAX_CHUNKS) || !(msg.i >= 0 && msg.i < msg.n)) return null
    if (!frame || frame.id !== msg.id) frame = { id: msg.id, parts: [], count: 0, n: msg.n }
    if (frame.n !== msg.n || frame.parts[msg.i] !== undefined) return null
    frame.parts[msg.i] = msg.d
    if (++frame.count < frame.n) return null
    const bytes = decode(frame.parts)
    frame = null
    return bytes
  }
}
