import fs from 'node:fs';
import path from 'node:path';
import { transform } from 'esbuild';

const files = [];

function walk(dir) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      walk(full);
    } else if (entry.name.endsWith('.js') || entry.name.endsWith('.jsx')) {
      files.push(full);
    }
  }
}

walk('src');
files.push('vite.config.js');

for (const file of files) {
  const source = fs.readFileSync(file, 'utf8');
  const loader = file.endsWith('.jsx') ? 'jsx' : 'js';
  await transform(source, { loader, sourcefile: file });
}

console.log(`Syntax & JSX check passed for ${files.length} JS/JSX files.`);
