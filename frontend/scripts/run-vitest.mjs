// Starts Vitest from this folder's real path.
//
// On Windows, a terminal can open the project as "d:\..." instead of "D:\...".
// Vitest then loads two copies of itself, and every test file fails with
// "Cannot read properties of undefined (reading 'config')".
// Starting Vitest from the path as Windows stores it avoids this.
// On other systems this simply runs Vitest.
import { spawnSync } from 'node:child_process'
import { realpathSync } from 'node:fs'
import { join } from 'node:path'

const projectDir = realpathSync.native(process.cwd())
const vitest = join(projectDir, 'node_modules', 'vitest', 'vitest.mjs')

const result = spawnSync(process.execPath, [vitest, ...process.argv.slice(2)], {
  cwd: projectDir,
  stdio: 'inherit',
})
process.exit(result.status ?? 1)
