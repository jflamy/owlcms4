import { f as fileResponse } from './file-response-nXWXQQWq.js';
import { s as scoreboardRegistry, p as pluginFile, c as contentTypeOf } from './scoreboard-registry-BI0pWyOe.js';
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
import './folders-OVtGgtQw.js';
import 'path';
import 'adm-zip';
import 'child_process';
import 'fs';
import 'url';
import 'angular-expressions';
import '@owlcms/tracker-core/scoring';
import './plugin-loader-hWTTALMr.js';
import 'crypto';
import 'acorn';
import 'magic-string';
import 'svelte/compiler';

async function GET({ params, request }) {
  await scoreboardRegistry.initialize();
  const file = pluginFile(scoreboardRegistry.getScoreboard(params.plugin), params.file);
  const headers = { "Content-Type": contentTypeOf(params.file), "Cache-Control": "no-cache", "X-Content-Type-Options": "nosniff" };
  return file && await fileResponse(file, { request, headers }) || new Response("Not found", { status: 404 });
}

export { GET };
//# sourceMappingURL=_server-CdhQlLpW.js.map
