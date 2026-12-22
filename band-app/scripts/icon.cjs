// Regenera el icono: node scripts/icon.cjs
const fs = require('node:fs')
const path = require('node:path')
const { Resvg } = require('@resvg/resvg-js')
const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 192 192"><circle cx="96" cy="96" r="92" fill="#0b1a12"/>
<path d="M68 146V98q0-26 26-26h12" fill="none" stroke="#00ff78" stroke-width="22" stroke-linecap="round"/><path d="M150 72l-44 38V34z" fill="#00ff78"/></svg>`
fs.writeFileSync(path.join(__dirname, '../src/common/icon.png'), new Resvg(svg).render().asPng())
