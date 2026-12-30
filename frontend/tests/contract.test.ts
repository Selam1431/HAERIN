import { existsSync, readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { ENDPOINTS } from '../src/api';

// Reads the repository's own OpenAPI file. It is skipped where the frontend is
// built alone, such as inside its Docker image.
const file = '../openapi.yaml';
describe.skipIf(!existsSync(file))('contract with the backend', () => {
  const methods = new Map<string, Set<string>>();
  let path = '';
  for (const line of (existsSync(file) ? readFileSync(file, 'utf8') : '').split(/\r?\n/)) {
    const p = /^ {2}(\/[^:]*):/.exec(line)?.[1];
    if (p) methods.set((path = p.replace(/\{\w+\}/g, '{}')), new Set());
    const m = /^ {4}(get|post|put|delete):/.exec(line)?.[1];
    if (m && path) methods.get(path)?.add(m);
  }
  it.each(ENDPOINTS)('%s %s is documented', (method, name) => {
    expect(methods.get(name.replace(/\{\w+\}/g, '{}'))).toContain(method);
  });
});
