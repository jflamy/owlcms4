import { j as json } from './index-Djsj11qr.js';
import crypto from 'crypto';
import { gzipSync, brotliCompressSync, constants } from 'zlib';
import { s as scoreboardRegistry, i as isCore, r as registerCache } from './scoreboard-registry-Dsg3vMV_.js';
import { competitionHub, logger } from '@owlcms/tracker-core';
import { s as sseBroker } from './sse-broker-D9gp3ssJ.js';
import { b as buildOptions } from './build-options-4i10R_Kb.js';
import { r as refreshResourcesForDocuments } from './document-refresh-DAxWdI8I.js';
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
import 'url';
import 'acorn';
import 'magic-string';
import 'svelte/compiler';
import 'node:url';
import './url-language-Di9rgs0B.js';

const responseCache = /* @__PURE__ */ new Map();
registerCache(responseCache);
const BROTLI_OPTS = { params: { [constants.BROTLI_PARAM_QUALITY]: 4 } };
function canonicalValue(v) {
  if (v === true || v === "true") return "true";
  if (v === false || v === "false") return "false";
  if (v == null) return "null";
  const n = typeof v === "number" ? v : typeof v === "string" && v.trim() && !isNaN(v) ? Number(v) : null;
  if (n !== null && Number.isFinite(n)) return String(Object.is(n, -0) ? 0 : n);
  return typeof v === "string" ? v.normalize("NFKC") : String(v);
}
function canonicalOptionsObject(options) {
  return Object.fromEntries(
    Object.entries(options || {}).sort(([a], [b]) => a.localeCompare(b)).map(([k, v]) => [k, canonicalValue(v)])
  );
}
function variantHash({ type, fop, options }) {
  const identity = {
    type: String(type).normalize("NFKC"),
    fop: String(fop || "").normalize("NFKC"),
    options: canonicalOptionsObject(options)
  };
  return crypto.createHash("sha256").update(JSON.stringify(identity)).digest("base64url");
}
async function GET({ url, request }) {
  try {
    const clientId = url.searchParams.get("clientId");
    if (clientId) {
      sseBroker.markSeen(clientId);
    }
    const protocolError = typeof competitionHub.getProtocolError === "function" ? competitionHub.getProtocolError() : null;
    if (protocolError) {
      return json({
        success: false,
        error: "protocol_mismatch",
        message: `OWLCMS protocol version mismatch: ${protocolError.reason}`,
        received: protocolError.received,
        minimum: protocolError.minimum
      }, { status: 503 });
    }
    await scoreboardRegistry.initialize();
    const type = url.searchParams.get("type") || "lifting-order";
    const fopName = url.searchParams.get("fop");
    const scoreboard = scoreboardRegistry.getScoreboard(type);
    const fopRequired = scoreboard?.config?.fopRequired !== false;
    if (!fopName && fopRequired) {
      return json({
        success: false,
        error: "missing_fop",
        message: "FOP name is required. Example: ?type=lifting-order&fop=Platform_A"
      }, { status: 400 });
    }
    const options = buildOptions({
      scoreboard,
      url,
      reservedKeys: /* @__PURE__ */ new Set(["type", "fop", "clientId", "noExpiry"]),
      registry: scoreboardRegistry
    });
    if (scoreboard?.config?.category === "documents") {
      await refreshResourcesForDocuments(scoreboard.config.requires || []);
    }
    if (fopName === "*") {
      const data = await scoreboardRegistry.processData(type, fopName, options);
      return json({
        success: true,
        type,
        fop: fopName,
        options,
        data,
        timestamp: Date.now()
      });
    }
    const currentVersion = competitionHub.getFopStateVersion?.({ fopName }) ?? null;
    if (currentVersion === null) {
      const data = await scoreboardRegistry.processData(type, fopName, options);
      return json({
        success: true,
        type,
        fop: fopName,
        options,
        data,
        timestamp: Date.now()
      });
    }
    const cacheKey = `scoreboard:${variantHash({ type, fop: fopName, options })}`;
    let cached = responseCache.get(cacheKey);
    if (!cached || cached.version !== currentVersion) {
      const data = await scoreboardRegistry.processData(type, fopName, options);
      const responseData = {
        success: true,
        type,
        fop: fopName,
        options,
        data,
        timestamp: Date.now()
      };
      const jsonString = JSON.stringify(responseData);
      const gzip = gzipSync(jsonString);
      const br = brotliCompressSync(jsonString, BROTLI_OPTS);
      const newEntry = { version: currentVersion, json: jsonString, gzip, br };
      const existing = responseCache.get(cacheKey);
      if (!existing || (existing.version ?? -1) <= currentVersion) {
        responseCache.set(cacheKey, newEntry);
        cached = newEntry;
        logger.debug(`[API /api/scoreboard] Cache MISS/UPDATE: ${cacheKey} (v${currentVersion})`);
      } else {
        cached = existing;
        logger.debug(`[API /api/scoreboard] Cache collision avoided: ${cacheKey} (kept v${existing.version})`);
      }
    } else {
      logger.debug(`[API /api/scoreboard] Cache HIT: ${cacheKey}`);
    }
    const acceptEncoding = request.headers.get("accept-encoding") || "";
    if (acceptEncoding.includes("br")) {
      return new Response(cached.br, {
        headers: {
          "Content-Type": "application/json",
          "Content-Encoding": "br",
          "Cache-Control": "no-cache",
          "Vary": "Accept-Encoding"
        }
      });
    }
    if (acceptEncoding.includes("gzip")) {
      return new Response(cached.gzip, {
        headers: {
          "Content-Type": "application/json",
          "Content-Encoding": "gzip",
          "Cache-Control": "no-cache",
          "Vary": "Accept-Encoding"
        }
      });
    }
    return new Response(cached.json, {
      headers: {
        "Content-Type": "application/json",
        "Cache-Control": "no-cache"
      }
    });
  } catch (error) {
    console.error("[API /api/scoreboard] Error:", error.message);
    return json({
      success: false,
      error: error.message,
      timestamp: Date.now()
    }, { status: 500 });
  }
}
async function POST({ request }) {
  try {
    await scoreboardRegistry.initialize();
    const body = await request.json();
    const action = body.action;
    if (action === "list_scoreboards") {
      const scoreboards = scoreboardRegistry.getAllScoreboards().filter((s) => !isCore(s.config));
      return json({
        success: true,
        scoreboards: scoreboards.map((s) => ({
          type: s.type,
          name: s.config.name,
          description: s.config.description,
          options: s.config.options
        }))
      });
    }
    if (action === "list_fops") {
      const { competitionHub: competitionHub2 } = await import('./sse-broker-D9gp3ssJ.js').then((n) => n.c);
      const fops = competitionHub2.getAvailableFOPs();
      return json({
        success: true,
        fops
      });
    }
    return json({
      success: false,
      error: "unknown_action",
      message: "Valid actions: list_scoreboards, list_fops"
    }, { status: 400 });
  } catch (error) {
    console.error("[API /api/scoreboard POST] Error:", error);
    return json({
      success: false,
      error: error.message
    }, { status: 500 });
  }
}

export { GET, POST };
//# sourceMappingURL=_server-D2-5S99s.js.map
