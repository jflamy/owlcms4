import { s as scoreboardRegistry, i as isCore, p as pageTexts } from './scoreboard-registry-CyvQdHOu.js';
import { competitionHub } from '@owlcms/tracker-core';
import { b as buildOptions } from './build-options-4i10R_Kb.js';
import { r as refreshResourcesForDocuments } from './document-refresh-DAxWdI8I.js';
import { e as error } from './index-Djsj11qr.js';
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

async function load({ params, url }) {
  try {
    await scoreboardRegistry.initialize();
    await scoreboardRegistry.refreshDropins();
    const type = params.scoreboard;
    const scoreboard = scoreboardRegistry.getScoreboard(type);
    if (!scoreboard || isCore(scoreboard.config)) {
      throw error(404, {
        message: `Scoreboard type "${type}" not found`,
        available: scoreboardRegistry.getAllScoreboards().map((s) => s.type)
      });
    }
    const fopRequired = scoreboard.config?.fopRequired !== false;
    let fopName = url.searchParams.get("fop");
    if (!fopName && fopRequired) {
      const availableFOPs = competitionHub.getAvailableFOPs();
      if (availableFOPs.length === 1) {
        fopName = availableFOPs[0];
        console.log(`[Scoreboard Route] Auto-selected single FOP: ${fopName}`);
      } else if (availableFOPs.length > 1) {
        throw error(400, {
          message: "FOP parameter is required (multiple FOPs available)",
          example: `/${type}?fop=Platform_A`,
          availableFOPs
        });
      } else {
        throw error(400, {
          message: "FOP parameter is required (no FOPs available yet - waiting for OWLCMS connection)",
          example: `/${type}?fop=Platform_A`
        });
      }
    } else if (!fopName && !fopRequired) {
      fopName = "*";
    }
    const options = buildOptions({
      scoreboard,
      url,
      reservedKeys: /* @__PURE__ */ new Set(["fop", "noExpiry"]),
      registry: scoreboardRegistry
    });
    if (scoreboard.config?.category === "documents") {
      await refreshResourcesForDocuments(scoreboard.config.requires || []);
    }
    let liveData = null;
    if (scoreboard.dataHelper) {
      try {
        liveData = await scoreboardRegistry.processData(type, fopName, options);
      } catch (err) {
        console.warn(`[Scoreboard Route] Failed to get live data for ${type}:`, err.message);
      }
    }
    const language = options.lang || options.language || "en";
    const returnData = {
      language,
      ...scoreboard.texts ? { texts: pageTexts(scoreboard.texts, language, scoreboard) } : {},
      scoreboardType: type,
      pluginPath: scoreboard.pluginPath || scoreboard.folderName,
      // For component loading
      dropinPages: scoreboardRegistry.getDropinPages(scoreboard),
      scoreboardName: scoreboard.config.name,
      scoreboardDescription: scoreboard.config.description,
      fopName,
      config: scoreboard.config,
      // Static config with defaults
      liveConfig: liveData?.config,
      // Current config with overrides (if available)
      ...liveData || {}
      // Include all data for skipRouteSSE plugins
    };
    returnData.options = options;
    return returnData;
  } catch (err) {
    console.error("[Scoreboard Route] Error:", err);
    if (err.status) throw err;
    throw error(500, { message: err.message });
  }
}

var _page_server = /*#__PURE__*/Object.freeze({
  __proto__: null,
  load: load
});

const index = 3;
let component_cache;
const component = async () => component_cache ??= (await import('./_page.svelte-Bav4AzT0.js')).default;
const server_id = "src/routes/[...scoreboard=scoreboard]/+page.server.js";
const imports = ["_app/immutable/nodes/3.-FQWkDlB.js","_app/immutable/chunks/ByDlzsCx.js","_app/immutable/chunks/CZC93b8e.js","_app/immutable/chunks/CxtfOWf-.js","_app/immutable/chunks/CWj6FrbW.js","_app/immutable/chunks/CwxOBB6x.js","_app/immutable/chunks/j6bTpuDp.js","_app/immutable/chunks/Df-ELpSR.js","_app/immutable/chunks/BegUEJS_.js","_app/immutable/chunks/D3lgJvh2.js","_app/immutable/chunks/T1BeAlAl.js"];
const stylesheets = ["_app/immutable/assets/3.T6MgS65-.css"];
const fonts = [];

export { component, fonts, imports, index, _page_server as server, server_id, stylesheets };
//# sourceMappingURL=3-dXy5Q6GI.js.map
