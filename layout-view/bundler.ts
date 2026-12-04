/**
 * A NitroUI bundler plugin that makes every NitroUI `View` a `LayoutView`: `nitro-ui-renderer`
 * resolves to `@nitro-ui-native-components/layout-view/renderer` for every importer but this
 * package. List it in the app's app.json, after plugins that alias `nitro-ui-renderer` for some
 * importers (those win):
 *
 *   "bundler": { "plugins": ["@nitro-ui-native-components/layout-view/bundler"] }
 *
 * `LayoutView` is a fork of one NitroUI version's `View` (see sync/), so the plugin swaps only when
 * the installed `nitro-ui-renderer` is in this package's peer range (`~X.Y.Z`: the same X.Y).
 * Otherwise it warns and leaves `View` alone, and views fall back to reading their frames.
 */
import { readFileSync, realpathSync } from 'node:fs'
import { createRequire } from 'node:module'
import { dirname, join, sep } from 'node:path'
import { fileURLToPath } from 'node:url'

interface Context {
  root: string
}

interface ResolveContext {
  resolve(source: string, importer: string | undefined, options?: { skipSelf?: boolean }): Promise<{ id: string } | null>
}

interface Plugin {
  name: string
  resolveId?(this: ResolveContext, source: string, importer: string | undefined): Promise<{ id: string } | null> | null
}

const name = '@nitro-ui-native-components/layout-view'
const own = realpathSync(dirname(fileURLToPath(import.meta.url))) + sep

function readJson(path: string): Record<string, unknown> {
  return JSON.parse(readFileSync(path, 'utf8')) as Record<string, unknown>
}

/** Whether `version` is in a `~X.Y.Z` range: the same major and minor. */
function inTildeRange(version: string, range: string): boolean {
  const wanted = /^~(\d+)\.(\d+)\./.exec(range)
  const found = /^(\d+)\.(\d+)\./.exec(version)
  return wanted !== null && found !== null && wanted[1] === found[1] && wanted[2] === found[2]
}

export default function layoutView(context: Context): Plugin {
  const fromRoot = join(context.root, 'package.json')
  const peers = readJson(join(own, 'package.json')).peerDependencies as Record<string, string>
  const range = peers['nitro-ui-renderer']!
  let version: string
  try {
    version = readJson(createRequire(fromRoot).resolve('nitro-ui-renderer/package.json')).version as string
  } catch {
    console.warn(`${name}: nitro-ui-renderer isn't installed; NitroUI's View is left as it is.`)
    return { name }
  }
  if (!inTildeRange(version, range)) {
    console.warn(
      `${name}: nitro-ui-renderer ${version} is outside ${range}, the NitroUI this LayoutView forks; ` +
        `NitroUI's View is left as it is, and views read their frames instead.`,
    )
    return { name }
  }
  return {
    name,
    resolveId(source, importer) {
      if (source !== 'nitro-ui-renderer' || importer === undefined) return null
      let path = importer
      try {
        path = realpathSync(importer)
      } catch {
        // a virtual module: not this package
      }
      if (path.startsWith(own)) return null
      return this.resolve(`${name}/renderer`, fromRoot, { skipSelf: true })
    },
  }
}
