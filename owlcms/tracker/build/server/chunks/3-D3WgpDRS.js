import { s as scoreboardRegistry, i as isCore } from './scoreboard-registry-DmmWuIAD.js';
import { competitionHub } from '@owlcms/tracker-core';
import { b as buildOptions } from './build-options-BUvhquwM.js';
import { r as refreshResourcesForDocuments } from './document-refresh-DAxWdI8I.js';
import { e as error } from './index-Djsj11qr.js';
import '@owlcms/tracker-core/utils';
import './celebrations-media-BG8OEdnt.js';
import 'node:crypto';
import 'node:fs';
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
    const returnData = {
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
const component = async () => component_cache ??= (await import('./_page.svelte-CGBVucr8.js')).default;
const server_id = "src/routes/[...scoreboard=scoreboard]/+page.server.js";
const imports = ["_app/immutable/nodes/3.CFlLlkG8.js","_app/immutable/chunks/CBxsvTX2.js","_app/immutable/chunks/B02OzE3Q.js","_app/immutable/chunks/PXmWlm-i.js","_app/immutable/chunks/CWj6FrbW.js","_app/immutable/chunks/YCbJj4P9.js","_app/immutable/chunks/CUni5J-S.js","_app/immutable/chunks/CeLKj0z5.js","_app/immutable/chunks/kA-S8BdF.js","_app/immutable/chunks/C7K_vQOb.js"];
const stylesheets = ["_app/immutable/assets/3.T6MgS65-.css"];
const fonts = [];

export { component, fonts, imports, index, _page_server as server, server_id, stylesheets };
//# sourceMappingURL=3-D3WgpDRS.js.map
