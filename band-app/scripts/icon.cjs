// Regenera el icono desde la marca: node scripts/icon.cjs
const fs = require('node:fs')
const path = require('node:path')
const { Resvg } = require('@resvg/resvg-js')
const svg = fs.readFileSync(path.join(__dirname, '../../docs/brand/rutaband-icon.svg'), 'utf8')
  .replace('<rect width="256" height="256" fill="#000"/>', '<circle cx="128" cy="128" r="126" fill="#000"/>')
const icon = new Resvg(svg, { fitTo: { mode: 'width', value: 192 } })
fs.writeFileSync(path.join(__dirname, '../src/common/icon.png'), icon.render().asPng())
