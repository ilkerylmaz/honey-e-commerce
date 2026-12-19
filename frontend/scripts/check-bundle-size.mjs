import { readFileSync } from 'node:fs';
import { gzipSync } from 'node:zlib';

/*
 * Fails when the JavaScript every page needs before it can start is over the limit (spec F6 §5.3).
 * Run it after `npm run build`. The built index.html names these files: the entry, and as
 * modulepreload everything the entry imports, so splitting the entry does not hide anything.
 */

const LIMIT_KB = 180;

const dist = new URL('../dist/', import.meta.url);
const html = readFileSync(new URL('index.html', dist), 'utf8');

const files = [...html.matchAll(/<(?:script|link)\b[^>]*>/g)]
  .map(([tag]) => tag)
  .filter((tag) => tag.startsWith('<script') || tag.includes('rel="modulepreload"'))
  .map((tag) => /(?:src|href)="\/([^"]+\.js)"/.exec(tag)?.[1])
  .filter((file) => file !== undefined);

if (files.length === 0) {
  throw new Error('dist/index.html loads no script: has the format of the build changed?');
}

let total = 0;
for (const file of files) {
  // 1 kB is 1000 bytes. Vite reports 1 to 2 kB more for the same file: it compresses a little less.
  const size = gzipSync(readFileSync(new URL(file, dist))).length / 1000;
  total += size;
  console.log(`${size.toFixed(1).padStart(7)} kB  ${file}`);
}
console.log(`${total.toFixed(1).padStart(7)} kB  in total, gzipped (limit ${LIMIT_KB} kB)`);

if (total > LIMIT_KB) {
  console.error(
    'The main bundle is over the limit. Load what not every page needs with a dynamic import().',
  );
  process.exitCode = 1;
}
