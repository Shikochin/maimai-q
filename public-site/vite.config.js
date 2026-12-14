import { createHash } from 'node:crypto'
import { readdirSync, readFileSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

const projectRoot = fileURLToPath(new URL('.', import.meta.url))
// The page knows its own version, so that 机厅与系统 can tell when an open page is older than
// the one this venue has deployed (docs/plans/version-api-plan.md).
const siteVersion = JSON.parse(
  readFileSync(resolve(projectRoot, 'public/queue-client-version.json'), 'utf8')
).version

// The files a page needs: its chunks, everything they import (also later, with import()) and
// the styles of those chunks. The website's worker keeps the website's files and the web
// management console's worker (/manage/sw.js) keeps the console's, so that neither installs the
// other's files. The website's two HTML entries share one script, so their own entry chunks are
// empty and never written: the website's files are found from every chunk the console does not
// reach.
function reachableFiles(bundle, roots) {
  const files = new Set()
  const visit = (fileName) => {
    if (files.has(fileName)) return
    const item = bundle[fileName]
    if (!item) return
    files.add(fileName)
    if (item.type !== 'chunk') return
    item.imports.forEach(visit)
    item.dynamicImports.forEach(visit)
    item.viteMetadata?.importedCss?.forEach((css) => files.add(css))
    item.viteMetadata?.importedAssets?.forEach((asset) => files.add(asset))
  }
  roots.forEach(visit)
  return files
}

// sw.js (1.2.0): the service worker of src/sw-template.js with this build's version and files, so
// that every build is a new worker that keeps exactly the files the pages need. Written after the
// bundle, from the files really in dist/assets: the empty chunks of the two HTML entries are in
// the bundle but never written, and a listed file that is missing would stop the worker
// installing (review 2026-12-05). manage/sw.js: the same for the web management console (plan
// docs/plans/management-additions-2026-12.md, 二), from src/manage/sw-template.js.
function serviceWorker() {
  return {
    name: 'maimai-q-service-worker',
    apply: 'build',
    writeBundle(options, bundle) {
      const outDir = options.dir || resolve(projectRoot, 'dist')
      const built = readdirSync(resolve(outDir, 'assets')).sort().map((fileName) => `assets/${fileName}`)
      const chunks = Object.values(bundle).filter((item) => item.type === 'chunk')
      const manageFiles = reachableFiles(bundle, chunks
        .filter((item) => item.isEntry && item.name === 'manage').map((item) => item.fileName))
      const siteFiles = reachableFiles(bundle, chunks
        .filter((item) => !manageFiles.has(item.fileName)).map((item) => item.fileName))
      // The console's own files are never the website's to keep (and the other way round).
      const siteBuilt = built.filter((fileName) => !manageFiles.has(fileName) || siteFiles.has(fileName))
      const manageBuilt = built.filter((fileName) => manageFiles.has(fileName))
      // jsQR reads the codes of 扫码 only where the browser cannot (Safari on iPhone) and is of no
      // use without a network, so it is not kept: phones that never need it do not download it
      // with every version (docs/mockups/web-scan-2026-12.html).
      const kept = siteBuilt.filter((fileName) => !fileName.startsWith('assets/jsQR-'))
      const precache = [
        '/',
        '/manifest.webmanifest',
        '/favicon.svg',
        '/icons/icon-192.png',
        ...kept.map((fileName) => `/${fileName}`)
      ]
      const digest = createHash('sha256').update(siteBuilt.join('\n')).digest('hex').slice(0, 12)
      const source = readFileSync(resolve(projectRoot, 'src/sw-template.js'), 'utf8')
        .replace("'__VERSION__'", JSON.stringify(`${siteVersion}-${digest}`))
        .replace('__PRECACHE__', JSON.stringify(precache))
      writeFileSync(resolve(outDir, 'sw.js'), source)

      const managePrecache = [
        '/manage/',
        '/manage/manifest.webmanifest',
        '/manage/icons/favicon.svg',
        '/manage/icons/icon-192.png',
        ...manageBuilt.map((fileName) => `/${fileName}`)
      ]
      const manageDigest = createHash('sha256').update(manageBuilt.join('\n')).digest('hex').slice(0, 12)
      const manageSource = readFileSync(resolve(projectRoot, 'src/manage/sw-template.js'), 'utf8')
        .replace("'__VERSION__'", JSON.stringify(`${siteVersion}-${manageDigest}`))
        .replace('__PRECACHE__', JSON.stringify(managePrecache))
      writeFileSync(resolve(outDir, 'manage/sw.js'), manageSource)
    }
  }
}

// A development server or preview that forwards /api/ to a venue server named when it is started
// (QUEUE_DEV_API_PROXY=…), so that the management console can sign in on the page's own origin.
// No address is written here.
const devApiProxy = process.env.QUEUE_DEV_API_PROXY
  ? { '/api': { target: process.env.QUEUE_DEV_API_PROXY, changeOrigin: true } }
  : undefined

export default defineConfig({
  plugins: [vue(), serviceWorker()],
  server: { proxy: devApiProxy },
  preview: { proxy: devApiProxy },
  define: {
    __QUEUE_SITE_VERSION__: JSON.stringify(siteVersion)
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    rollupOptions: {
      input: {
        index: resolve(projectRoot, 'index.html'),
        queueStatus: resolve(projectRoot, 'queue-status/index.html'),
        manage: resolve(projectRoot, 'manage/index.html')
      }
    }
  }
})
