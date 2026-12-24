import { j as json } from './index-Djsj11qr.js';
import { c as competitionHub } from './index-In2huVvy.js';
import { s as scoreboardRegistry } from './scoreboard-registry-BpGB95do.js';
import 'events';
import 'path';
import 'fs';
import 'adm-zip';
import 'url';
import 'ws';
import './celebrations-media-BG8OEdnt.js';
import 'node:crypto';
import 'node:fs';
import 'node:path';
import 'node:os';
import 'json5';
import './folders-8MefNjby.js';
import 'child_process';
import 'angular-expressions';
import './plugin-loader-D5WokUek.js';
import 'crypto';
import 'acorn';
import 'magic-string';
import 'svelte/compiler';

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
  const { competitionHub: competitionHub2 } = await import('./index-In2huVvy.js').then((n) => n.D);
  return json({
    isReady: competitionHub2.isReady(),
    fops: competitionHub2.getAvailableFOPs(),
    timestamp: Date.now()
  });
}

export { GET, POST };
//# sourceMappingURL=_server-4ZrGHfN4.js.map
