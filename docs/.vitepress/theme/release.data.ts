import { spawnSync } from 'node:child_process'

declare const data: string | null
export { data }

export default {
  load() {
    const tags = spawnSync('git', ['tag', '--sort=-version:refname', '--list', 'v*'], { encoding: 'utf8' })
    if (tags.status !== 0) return null
    return tags.stdout.split('\n').find(tag => /^v\d+\.\d+\.\d+$/.test(tag)) ?? null
  }
}
