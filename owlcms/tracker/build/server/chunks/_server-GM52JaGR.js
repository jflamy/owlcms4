import { readFileSync } from 'fs';
import { b as dropinClientFile } from './plugin-loader-D_9A7qcX.js';
import 'path';
import 'crypto';
import 'url';
import 'acorn';
import 'magic-string';
import 'svelte/compiler';
import './folders-DUlx5ECK.js';

function GET({ params }) {
  const file = dropinClientFile(params.path);
  if (!file) return new Response("Not found", { status: 404 });
  return new Response(readFileSync(file), {
    headers: { "content-type": "text/javascript; charset=utf-8", "cache-control": "public, max-age=31536000, immutable" }
  });
}

export { GET };
//# sourceMappingURL=_server-GM52JaGR.js.map
