const fs = require('node:fs')
const path = require('node:path')
const { execFileSync } = require('node:child_process')
const { X509Certificate } = require('node:crypto')
const manifest = require('../src/manifest.json')

const mode = 'release'
const root = path.resolve(__dirname, '..')
const signing = path.resolve(root, '..', 'signing')
const tmp = path.join(root, '.tmp')
fs.mkdirSync(tmp, { recursive: true })

// Toolkit 2.0.5 creates a sibling .temp_<project> and a user-profile .vela.
// Give it a fresh working directory so both stay inside this project.
const scratch = fs.mkdtempSync(path.join(tmp, 'aiot-'))
const cwd = path.join(scratch, 'project')
try {
  fs.mkdirSync(cwd)
  for (const item of ['src', 'package.json']) {
    fs.cpSync(path.join(root, item), path.join(cwd, item), { recursive: true })
  }
  // Mismo certificado que la app del teléfono.
  fs.mkdirSync(path.join(cwd, 'sign'))
  for (const item of ['private.pem', 'certificate.pem']) fs.copyFileSync(path.join(signing, item), path.join(cwd, 'sign', item))
  execFileSync(process.execPath, [require.resolve('aiot-toolkit/lib/bin.js'), mode], {
    cwd,
    stdio: 'inherit',
    env: { ...process.env, HOME: scratch, USERPROFILE: scratch, TEMP: scratch, TMP: scratch, TMPDIR: scratch }
  })

  // Some CLI errors return exit code zero. Accept only a fresh, locally signed RPK.
  const output = path.join(cwd, 'dist')
  const suffix = 'release'
  const name = fs.existsSync(output) && fs.readdirSync(output).find(file =>
    file.startsWith(manifest.package + '.' + suffix + '.') && file.endsWith('.rpk'))
  if (!name) throw new Error('AIoT did not produce an RPK')
  const rpk = fs.readFileSync(path.join(output, name))
  const certDir = fs.existsSync(path.join(cwd, 'sign', suffix, 'certificate.pem')) ? suffix : ''
  const cert = new X509Certificate(fs.readFileSync(path.join(cwd, 'sign', certDir, 'certificate.pem')))
  if (!rpk.includes(cert.raw)) throw new Error('Expected signing certificate missing from RPK')

  fs.mkdirSync(path.join(root, 'dist'), { recursive: true })
  fs.writeFileSync(path.join(root, 'dist', 'rutaband.rpk'), rpk)
  console.log('dist/rutaband.rpk (' + rpk.length + ' bytes)')
} finally {
  fs.rmSync(scratch, { recursive: true, force: true, maxRetries: 3 })
}
