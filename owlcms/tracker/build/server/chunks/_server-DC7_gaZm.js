import { j as json } from './index-Djsj11qr.js';
import { competitionHub } from '@owlcms/tracker-core';
import { s as scoreboardRegistry } from './scoreboard-registry-DmmWuIAD.js';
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

async function POST({ url }) {
  try {
    const fullRefresh = url.searchParams.get("fullRefresh") === "true";
    console.log("[API] Refresh requested: fullRefresh=" + fullRefresh);
    let refresh = null;
    if (fullRefresh) {
      refresh = await competitionHub.requestFullRefresh();
    }
    const cacheEpoch = scoreboardRegistry.flushCaches();
    const fops = competitionHub.getAvailableFOPs();
    for (const fop of fops) {
      competitionHub.emit("fop_update", {
        fop,
        data: { refreshTriggered: true, cacheEpoch },
        timestamp: Date.now()
      });
    }
    competitionHub.emit("fop_update", {
      fop: "ALL",
      data: { refreshTriggered: true, cacheEpoch },
      timestamp: Date.now()
    });
    return json({
      success: true,
      message: fullRefresh ? !refresh.sent ? "Full refresh requested but no active OWLCMS connection" : refresh.timedOut.length > 0 ? `Full refresh - timed out waiting for ${refresh.timedOut.join(", ")}` : "Full refresh - fresh data received from OWLCMS" : "Plugin caches flushed - browsers notified to re-fetch",
      fullRefresh,
      ...refresh ? { refreshed: refresh.received, timedOut: refresh.timedOut } : {},
      cacheEpoch,
      browsersNotified: fops.length + 1,
      timestamp: Date.now()
    });
  } catch (err) {
    console.error("[API] Refresh error:", err);
    return json({
      error: "internal_error",
      message: err.message,
      timestamp: Date.now()
    }, { status: 500 });
  }
}
async function GET() {
  const { competitionHub: competitionHub2 } = await import('@owlcms/tracker-core');
  return json({
    isReady: competitionHub2.isReady(),
    fops: competitionHub2.getAvailableFOPs(),
    timestamp: Date.now()
  });
}

export { GET, POST };
//# sourceMappingURL=_server-DC7_gaZm.js.map
