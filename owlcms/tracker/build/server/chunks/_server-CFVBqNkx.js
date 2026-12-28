import { f as fileResponse } from './file-response-nXWXQQWq.js';
import { s as scoreboardRegistry, p as pluginFile, c as contentTypeOf } from './scoreboard-registry-DmmWuIAD.js';
import 'node:fs';
import 'node:fs/promises';
import 'node:stream';
import '@owlcms/tracker-core';
import '@owlcms/tracker-core/utils';
import './celebrations-media-BG8OEdnt.js';
import 'node:crypto';
import 'node:path';
import 'node:os';
import 'json5';
import 'adm-zip';
import 'child_process';
import 'fs';
import 'path';
import 'angular-expressions';
import '@owlcms/tracker-core/scoring';
import './folders-B3AsHicd.js';
import './plugin-loader-DHz69W4V.js';
import 'crypto';
import 'url';
import 'acorn';
import 'magic-string';
import 'svelte/compiler';
import 'node:url';

async function GET({ params, request }) {
  await scoreboardRegistry.initialize();
  const file = pluginFile(scoreboardRegistry.getScoreboard(params.plugin), params.file);
  const headers = { "Content-Type": contentTypeOf(params.file), "Cache-Control": "no-cache", "X-Content-Type-Options": "nosniff" };
  return file && await fileResponse(file, { request, headers }) || new Response("Not found", { status: 404 });
}

export { GET };
//# sourceMappingURL=_server-CFVBqNkx.js.map
