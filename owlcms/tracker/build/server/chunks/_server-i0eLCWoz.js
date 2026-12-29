import { s as scoreboardRegistry } from './scoreboard-registry-BiWhTsEx.js';
import { b as buildOptions } from './build-options-4i10R_Kb.js';
import { f as fileResponse } from './file-response-DNVAkpU1.js';
import '@owlcms/tracker-core';
import '@owlcms/tracker-core/utils';
import 'node:fs';
import 'node:path';
import './folders-B3AsHicd.js';
import 'path';
import './celebrations-media-BG8OEdnt.js';
import 'node:crypto';
import 'node:os';
import 'json5';
import 'adm-zip';
import 'child_process';
import 'fs';
import 'angular-expressions';
import '@owlcms/tracker-core/scoring';
import './plugin-loader-DHz69W4V.js';
import 'crypto';
import 'url';
import 'acorn';
import 'magic-string';
import 'svelte/compiler';
import 'node:url';
import './url-language-Di9rgs0B.js';
import 'node:fs/promises';
import 'node:stream';

async function GET({ url, request }) {
  await scoreboardRegistry.initialize();
  const scoreboard = scoreboardRegistry.getScoreboard(url.searchParams.get("plugin"));
  const name = url.searchParams.get("name");
  if (!scoreboard?.getAsset || !name) return new Response("Not found", { status: 404 });
  const options = buildOptions({
    scoreboard,
    url,
    reservedKeys: /* @__PURE__ */ new Set(["plugin", "name", "v", "play"]),
    registry: scoreboardRegistry
  });
  const asset = await scoreboard.getAsset({ name, options });
  if (!asset) return new Response("Not found", { status: 404 });
  const keep = url.searchParams.has("v") && !url.searchParams.has("play");
  const headers = {
    "Content-Type": asset.contentType,
    "Cache-Control": keep ? "public, max-age=31536000, immutable" : "no-store",
    // an SVG opened by itself must not run scripts
    "Content-Security-Policy": "default-src 'none'; style-src 'unsafe-inline'; img-src data:",
    "X-Content-Type-Options": "nosniff"
  };
  if (!asset.file) return new Response(asset.content, { headers });
  return await fileResponse(asset.file, { request, headers }) || new Response("Not found", { status: 404 });
}

export { GET };
//# sourceMappingURL=_server-i0eLCWoz.js.map
