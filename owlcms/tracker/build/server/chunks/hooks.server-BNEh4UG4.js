import '@owlcms/tracker-core';
import { s as scoreboardRegistry } from './scoreboard-registry-B9U-b89-.js';
import fs from 'fs';
import path from 'path';
import 'http-proxy-middleware';
import { l as localAssetFolders, i as isPluginFileAddress } from './folders-B3AsHicd.js';
import '@owlcms/tracker-core/utils';
import 'node:fs';
import 'node:path';
import './celebrations-media-BG8OEdnt.js';
import 'node:crypto';
import 'node:os';
import 'json5';
import 'adm-zip';
import 'child_process';
import 'angular-expressions';
import '@owlcms/tracker-core/scoring';
import './plugin-loader-DHz69W4V.js';
import 'crypto';
import 'url';
import 'acorn';
import 'magic-string';
import 'svelte/compiler';
import 'node:url';

const CONFIGURED_OWLCMS_URL = String(process.env.OWLCMS_URL || "").trim();
const TARGET_STATE_KEY = "__owlcmsTrackerTarget";
if (CONFIGURED_OWLCMS_URL) {
  globalThis[TARGET_STATE_KEY] = CONFIGURED_OWLCMS_URL;
} else if (!Object.prototype.hasOwnProperty.call(globalThis, TARGET_STATE_KEY)) {
  globalThis[TARGET_STATE_KEY] = null;
}
function isProxyPath(url = "") {
  return url === "/proxy" || url.startsWith("/proxy/") || url.startsWith("/proxy?");
}
function isProxyReferer(referer = "") {
  const raw = String(referer || "").trim();
  if (!raw) return false;
  try {
    return isProxyPath(new URL(raw).pathname);
  } catch {
    return isProxyPath(raw);
  }
}
function resolveLocalAssetAction(reqUrl, referer, folders) {
  const pathname = String(reqUrl || "/").split("?")[0];
  const relativePath = pathname.startsWith("/local/") ? pathname.slice("/local/".length) : pathname.replace(/^\/+/, "");
  let decodedPath;
  try {
    decodedPath = decodeURIComponent(relativePath);
  } catch {
    return { action: "forbidden", filePath: null };
  }
  const candidates = [];
  for (const folder of [folders].flat()) {
    const resolvedDir = path.resolve(folder);
    const resolvedPath = path.resolve(resolvedDir, decodedPath);
    if (resolvedPath !== resolvedDir && !resolvedPath.startsWith(resolvedDir + path.sep)) {
      return { action: "forbidden", filePath: null };
    }
    const [top] = path.relative(resolvedDir, resolvedPath).split(path.sep);
    if (top.toLowerCase() !== "plugins") candidates.push(resolvedPath);
  }
  if (isProxyReferer(referer)) {
    return { action: "proxy", filePath: null };
  }
  const filePath = candidates.find((candidate) => fs.statSync(candidate, { throwIfNoEntry: false })?.isFile());
  if (filePath) {
    return { action: "local", filePath };
  }
  return { action: "not_found", filePath: null };
}
const LEARNING_MODE = process.env.LEARNING_MODE === "true";
scoreboardRegistry.initialize().then(() => {
  console.log("[Hooks] Scoreboard registry initialized - plugin event listeners active");
}).catch((err) => {
  console.error("[Hooks] Failed to initialize scoreboard registry:", err.message);
});
console.log("");
console.log("═══════════════════════════════════════════════════════");
console.log("   OWLCMS Competition Tracker - Ready");
console.log("═══════════════════════════════════════════════════════");
console.log("");
console.log("WebSocket: ws://localhost:8096/ws");
console.log("");
console.log("Web interface: http://localhost:8096");
if (LEARNING_MODE) {
  console.log("Learning Mode: Capturing messages to samples/");
}
console.log("═══════════════════════════════════════════════════════");
if (!globalThis.__hooksServerListenersAttached) {
  globalThis.__hooksServerListenersAttached = true;
  process.on("uncaughtException", (error) => {
    if (error && (error.code === "ECONNRESET" || error.message === "read ECONNRESET")) {
      console.warn("[Crash] Ignored ECONNRESET:", error.message);
      return;
    }
    console.error("");
    console.error("❌ ═══════════════════════════════════════════════════════");
    console.error("❌ UNCAUGHT EXCEPTION - SERVER CRASHING");
    console.error("❌ ═══════════════════════════════════════════════════════");
    console.error("[Crash] Error:", error.message);
    console.error("[Crash] Stack:", error.stack);
    console.error("[Crash] Time:", (/* @__PURE__ */ new Date()).toISOString());
    console.error("❌ ═══════════════════════════════════════════════════════");
    console.error("");
    process.exit(1);
  });
  process.on("unhandledRejection", (reason, promise) => {
    console.error("");
    console.error("⚠️  ═══════════════════════════════════════════════════════");
    console.error("⚠️  UNHANDLED PROMISE REJECTION");
    console.error("⚠️  ═══════════════════════════════════════════════════════");
    console.error("[Rejection] Reason:", reason);
    console.error("[Rejection] Promise:", promise);
    console.error("[Rejection] Time:", (/* @__PURE__ */ new Date()).toISOString());
    console.error("⚠️  ═══════════════════════════════════════════════════════");
    console.error("");
  });
  process.on("warning", (warning) => {
    console.warn("");
    console.warn("⚠️  PROCESS WARNING");
    console.warn("[Warning]", warning.name, ":", warning.message);
    if (warning.stack) console.warn("[Stack]", warning.stack);
    console.warn("");
  });
  setInterval(() => {
    const memUsage = process.memoryUsage();
    const heapUsedMB = Math.round(memUsage.heapUsed / 1024 / 1024);
    const heapTotalMB = Math.round(memUsage.heapTotal / 1024 / 1024);
    const rssOMB = Math.round(memUsage.rss / 1024 / 1024);
    if (rssOMB > 800) {
      console.warn(`[Memory] ⚠️  HIGH: RSS ${rssOMB}MB, Heap ${heapUsedMB}MB/${heapTotalMB}MB`);
    } else if (rssOMB > 500) {
      console.log(`[Memory] RSS ${rssOMB}MB, Heap ${heapUsedMB}MB/${heapTotalMB}MB`);
    }
  }, 12e4);
}
let hasShownFirstRequest = false;
async function handle({ event, resolve }) {
  if (!hasShownFirstRequest) {
    hasShownFirstRequest = true;
    console.log("[Server] Ready to process HTTP requests");
    console.log("");
  }
  if (event.url.pathname.startsWith("/local/")) {
    const fs2 = await import('fs');
    const path2 = await import('path');
    const { action, filePath } = resolveLocalAssetAction(event.url.pathname, null, localAssetFolders());
    if (action === "forbidden") {
      return new Response("Forbidden", { status: 403 });
    }
    try {
      if (action === "local") {
        const fileBuffer = fs2.readFileSync(filePath);
        const ext = path2.extname(filePath).toLowerCase();
        const mimeTypes = {
          ".html": "text/html; charset=utf-8",
          ".htm": "text/html; charset=utf-8",
          ".svg": "image/svg+xml",
          ".png": "image/png",
          ".jpg": "image/jpeg",
          ".jpeg": "image/jpeg",
          ".gif": "image/gif",
          ".webp": "image/webp",
          ".css": "text/css",
          ".js": "application/javascript"
        };
        const contentType = mimeTypes[ext] || "application/octet-stream";
        return new Response(fileBuffer, {
          status: 200,
          headers: {
            "Content-Type": contentType,
            "Cache-Control": "public, max-age=3600"
          }
        });
      }
    } catch (error) {
    }
    if (action === "not_found" && isPluginFileAddress(event.url.pathname)) return resolve(event);
    return new Response("Not Found", { status: 404 });
  }
  return resolve(event);
}

export { handle };
//# sourceMappingURL=hooks.server-BNEh4UG4.js.map
