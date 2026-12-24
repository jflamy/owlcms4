/**
 * OWLCMS Reverse Proxy
 *
 * Proxies OWLCMS display routes (/displays/...) and their Vaadin runtime assets
 * to the configured OWLCMS server (OWLCMS_URL / setOwlcmsTarget), enabling:
 * - Direct top-level access (e.g., vMix, OBS, browser tabs) via /proxy/displays/...
 * - Same-origin iframe embedding inside Tracker pages (e.g., Celebrations)
 * - Vaadin PUSH (WebSocket) to work through the proxy
 *
 * Non-display OWLCMS routes (officials/admin pages) and cross-site requests are
 * refused (see isAllowedProxyRequest). OWLCMS response headers are forwarded unchanged.
 *
 * Usage:
 * - Dev: attachProxyToViteServer(server)
 * - Prod: createOwlcmsProxyMiddleware() with middleware.upgrade() for WebSocket upgrades
 */

import fs from 'fs';
import path from 'path';
import { createProxyMiddleware } from 'http-proxy-middleware';

// Used only to initialize http-proxy-middleware. Requests are gated until a
// real target is available.
const PROXY_INITIALIZATION_URL = 'http://owlcms-unconfigured.invalid';
const CONFIGURED_OWLCMS_URL = String(process.env.OWLCMS_URL || '').trim();
const TARGET_STATE_KEY = '__owlcmsTrackerTarget';

if (CONFIGURED_OWLCMS_URL) {
  globalThis[TARGET_STATE_KEY] = CONFIGURED_OWLCMS_URL;
} else if (!Object.prototype.hasOwnProperty.call(globalThis, TARGET_STATE_KEY)) {
  globalThis[TARGET_STATE_KEY] = null;
}

/**
 * Get the explicitly configured OWLCMS target URL.
 */
export function getOwlcmsTarget() {
  return globalThis[TARGET_STATE_KEY] || null;
}

/**
 * Update the OWLCMS target URL at runtime
 * @param {string} target - New OWLCMS base URL (e.g., http://192.168.1.42:8080)
 */
export function setOwlcmsTarget(target) {
  const normalizedTarget = String(target || '').trim();
  globalThis[TARGET_STATE_KEY] = normalizedTarget || null;
  console.log(`[OWLCMS Proxy] ${normalizedTarget ? `Updated target to ${normalizedTarget}` : 'Cleared target'}`);
}

export function resolveOwlcmsTarget({ remoteAddress, port = 8080, scheme = 'http' } = {}) {
  let host = String(remoteAddress || '').trim();
  if (!host || host === 'unknown remote') return null;

  if (host.startsWith('::ffff:') && host.slice(7).includes('.')) {
    host = host.slice(7);
  } else {
    if (host.startsWith('[') && host.endsWith(']')) {
      host = host.slice(1, -1);
    }
    if (host.includes(':')) {
      host = `[${host.replace('%', '%25')}]`;
    }
  }

  const normalizedPort = Number(port);
  if (!Number.isInteger(normalizedPort) || normalizedPort < 1 || normalizedPort > 65535) {
    return null;
  }

  const normalizedScheme = String(scheme || '').trim().toLowerCase();
  if (normalizedScheme !== 'http' && normalizedScheme !== 'https') {
    return null;
  }

  return `${normalizedScheme}://${host}:${normalizedPort}`;
}

export function updateOwlcmsTargetFromConnection(connectionInfo) {
  if (CONFIGURED_OWLCMS_URL) return getOwlcmsTarget();

  const target = resolveOwlcmsTarget(connectionInfo);
  if (target) setOwlcmsTarget(target);
  return target;
}

export function clearOwlcmsTargetFromDisconnection() {
  if (CONFIGURED_OWLCMS_URL) return getOwlcmsTarget();
  setOwlcmsTarget(null);
  return null;
}

export function isProxyPath(url = '') {
  return url === '/proxy' || url.startsWith('/proxy/') || url.startsWith('/proxy?');
}

export function isLocalPath(url = '') {
  return url.startsWith('/local/');
}

export function isProxyReferer(referer = '') {
  const raw = String(referer || '').trim();
  if (!raw) return false;
  try {
    return isProxyPath(new URL(raw).pathname);
  } catch {
    return isProxyPath(raw);
  }
}

export function rewriteProxyPath(reqPath = '/') {
  const stripped = String(reqPath || '/').replace(/^\/proxy(?=\/|\?|$)/, '');
  if (!stripped || stripped.startsWith('?')) {
    return `/${stripped}`;
  }
  return stripped.startsWith('/') ? stripped : `/${stripped}`;
}

export function rewriteLocalProxyPath(reqPath = '/') {
  const raw = String(reqPath || '/');
  if (raw === '/local' || raw.startsWith('/local/') || raw.startsWith('/local?')) {
    return raw;
  }
  return `/local${raw.startsWith('/') ? '' : '/'}${raw}`;
}

export function rewriteProxyRedirectLocation(location, targetOrigin) {
  const raw = String(location || '').trim();
  if (!raw) return raw;
  if (isProxyPath(raw)) return raw;
  if (raw.startsWith('/') && !raw.startsWith('//')) {
    return `/proxy${raw}`;
  }
  try {
    const parsedLocation = new URL(raw);
    const parsedTarget = new URL(String(targetOrigin || '').trim());
    if (parsedLocation.origin === parsedTarget.origin) {
      return `/proxy${parsedLocation.pathname}${parsedLocation.search}${parsedLocation.hash}`;
    }
  } catch {
    // Leave non-HTTP or unparseable Location headers unchanged.
  }
  return raw;
}

const ALLOWED_VAADIN_REQUEST_TYPES = new Set(['init', 'uidl', 'heartbeat', 'push', 'oldbrowser']);
const FRAME_FETCH_DESTS = new Set(['iframe', 'frame', 'embed', 'object']);

function isAllowedDisplayRoute(routePath) {
  let normalized;
  try {
    normalized = new URL(routePath.startsWith('/') ? routePath : `/${routePath}`, 'http://owlcms.invalid').pathname;
  } catch {
    return false;
  }
  return normalized.startsWith('/displays/') || normalized === '/displaylogin';
}

/**
 * Check whether the rewritten OWLCMS path is a display route or a Vaadin runtime
 * asset required to render and update a proxied display.
 */
export function isAllowedOwlcmsProxyPath(reqUrl = '', { upgrade = false } = {}) {
  const targetUrl = rewriteProxyPath(reqUrl);
  let parsed;
  try {
    parsed = new URL(targetUrl, 'http://owlcms.invalid');
  } catch {
    return false;
  }

  let pathname;
  try {
    pathname = decodeURIComponent(parsed.pathname);
  } catch {
    return false;
  }
  // Re-normalize after decoding percent-encoded dot segments (e.g. %2e%2e).
  try {
    pathname = new URL(pathname, 'http://owlcms.invalid').pathname;
  } catch {
    return false;
  }

  if (upgrade) {
    if (pathname.startsWith('/VAADIN/')) return true;
    return pathname === '/' && parsed.searchParams.get('v-r') === 'push';
  }

  if (
    pathname.startsWith('/displays/') ||
    pathname === '/displaylogin' ||
    pathname.startsWith('/VAADIN/') ||
    pathname.startsWith('/lumo/') ||
    pathname.startsWith('/local/') ||
    pathname.startsWith('/icons/') ||
    pathname.startsWith('/styles/') ||
    pathname === '/styles.css' ||
    pathname === '/favicon.ico'
  ) {
    return true;
  }

  if (pathname === '/') {
    const vaadinRequest = parsed.searchParams.get('v-r');
    if (!vaadinRequest || !ALLOWED_VAADIN_REQUEST_TYPES.has(vaadinRequest)) {
      return false;
    }
    if (vaadinRequest === 'init') {
      const location = parsed.searchParams.get('location') || '';
      const locationPath = location.split(/[?#]/)[0];
      return isAllowedDisplayRoute(locationPath);
    }
    return true;
  }

  return false;
}

/**
 * Decide how Tracker should handle a /local/* request:
 * - 'forbidden': path traversal or invalid encoding
 * - 'proxy': the Referer is a /proxy page (for OWLCMS versions predating base-relative asset URLs)
 * - 'local': serve from the first of Tracker's folders that has the file
 * - 'not_found': in none of these folders, or a prepared drop-in of cache/plugins/
 */
export function resolveLocalAssetAction(reqUrl, referer, folders) {
  const pathname = String(reqUrl || '/').split('?')[0];
  const relativePath = pathname.startsWith('/local/')
    ? pathname.slice('/local/'.length)
    : pathname.replace(/^\/+/, '');

  let decodedPath;
  try {
    decodedPath = decodeURIComponent(relativePath);
  } catch {
    return { action: 'forbidden', filePath: null };
  }

  const candidates = [];
  for (const folder of [folders].flat()) {
    const resolvedDir = path.resolve(folder);
    const resolvedPath = path.resolve(resolvedDir, decodedPath);
    if (resolvedPath !== resolvedDir && !resolvedPath.startsWith(resolvedDir + path.sep)) {
      return { action: 'forbidden', filePath: null };
    }
    const [top] = path.relative(resolvedDir, resolvedPath).split(path.sep);
    if (top.toLowerCase() !== 'plugins') candidates.push(resolvedPath);
  }

  if (isProxyReferer(referer)) {
    return { action: 'proxy', filePath: null };
  }
  const filePath = candidates.find((candidate) => fs.statSync(candidate, { throwIfNoEntry: false })?.isFile());
  if (filePath) {
    return { action: 'local', filePath };
  }
  return { action: 'not_found', filePath: null };
}

/**
 * Create a proxy middleware forwarding /local/* requests made by proxied OWLCMS pages
 * to the feeding OWLCMS server.
 */
export function createOwlcmsLocalProxyMiddleware(options = {}) {
  const fixedTarget = options.target;
  const currentOwlcmsTarget = () => fixedTarget || getOwlcmsTarget();
  const proxy = createProxyMiddleware({
    target: currentOwlcmsTarget() || PROXY_INITIALIZATION_URL,
    router: currentOwlcmsTarget,
    changeOrigin: true,
    ws: false,
    pathRewrite: rewriteLocalProxyPath,
    on: {
      error: (err, req, res) => {
        console.error(`[OWLCMS Proxy] Error proxying local asset ${req?.url || ''}:`, err.message);
        if (res && typeof res.writeHead === 'function') {
          if (!res.headersSent) {
            res.writeHead(502, { 'Content-Type': 'text/plain' });
          }
          res.end('Proxy error: Could not connect to OWLCMS');
        }
      }
    }
  });
  return (req, res, next) => {
    if (!currentOwlcmsTarget()) {
      res.statusCode = 503;
      res.setHeader('Content-Type', 'text/plain');
      res.setHeader('Retry-After', '5');
      res.end('OWLCMS proxy target unavailable; try again later');
      return;
    }
    return proxy(req, res, next);
  };
}

function firstHeaderValue(value) {
  return String(Array.isArray(value) ? value[0] : value ?? '').split(',')[0].trim();
}

/**
 * Decide whether a request may use the proxy.
 * - Allows OWLCMS display routes (/displays/...) and Vaadin runtime assets both
 *   top-level (vMix, OBS, direct tabs) and in same-origin Tracker iframes (Celebrations).
 * - Refuses non-display OWLCMS routes (officials/admin pages) and cross-site requests.
 * - WebSocket upgrades must be same-origin and target Vaadin push.
 * @param {Object} req - Node request (`url` and `headers` are inspected)
 * @param {Object} [options]
 * @param {boolean} [options.upgrade] - true for WebSocket upgrade requests
 * @returns {boolean}
 */
export function isAllowedProxyRequest(req, { upgrade = false } = {}) {
  const headers = req?.headers || {};
  const site = firstHeaderValue(headers['sec-fetch-site']).toLowerCase();

  if (upgrade) {
    if (req?.url !== undefined && !isAllowedOwlcmsProxyPath(req.url, { upgrade: true })) {
      return false;
    }
    if (site) return site === 'same-origin';
    const origin = firstHeaderValue(headers.origin);
    const host = (firstHeaderValue(headers['x-forwarded-host']) || firstHeaderValue(headers.host)).toLowerCase();
    if (!origin || !host) return false;
    try {
      return new URL(origin).host.toLowerCase() === host;
    } catch {
      return false;
    }
  }

  if (site === 'cross-site') {
    return false;
  }

  const dest = firstHeaderValue(headers['sec-fetch-dest']).toLowerCase();
  if (FRAME_FETCH_DESTS.has(dest) && site !== 'same-origin') {
    return false;
  }

  return isAllowedOwlcmsProxyPath(req?.url || '');
}

/**
 * Create the proxy middleware for OWLCMS. The result is a Connect middleware that
 * refuses requests failing isAllowedProxyRequest, and has an `upgrade(req, socket, head)`
 * method that applies the same gate to WebSocket upgrades.
 * @param {Object} options - Configuration options
 * @param {string} options.target - OWLCMS server URL (default: setOwlcmsTarget / OWLCMS_URL)
 * @returns {Function} Express/Connect middleware
 */
export function createOwlcmsProxyMiddleware(options = {}) {
  const fixedTarget = options.target;
  const currentOwlcmsTarget = () => fixedTarget || getOwlcmsTarget();

  console.log(`[OWLCMS Proxy] Creating proxy with ${currentOwlcmsTarget() ? `target ${currentOwlcmsTarget()}` : 'no target yet'}`);

  const proxy = createProxyMiddleware({
    target: currentOwlcmsTarget() || PROXY_INITIALIZATION_URL,
    // Always the configured target, never taken from the request
    router: currentOwlcmsTarget,
    changeOrigin: true,
    // Upgrades are wired explicitly through the gate below; ws:true would make the
    // proxy subscribe to the server 'upgrade' event itself and bypass it.
    ws: false,

    // Remove /proxy prefix when forwarding to OWLCMS
    pathRewrite: rewriteProxyPath,

    on: {
      proxyRes: (proxyRes) => {
        if (typeof proxyRes.headers.location === 'string') {
          proxyRes.headers.location = rewriteProxyRedirectLocation(
            proxyRes.headers.location,
            currentOwlcmsTarget()
          );
        }
      },
      error: (err, req, res) => {
        console.error(`[OWLCMS Proxy] Error proxying ${req?.url || ''}:`, err.message);
        if (res && res.writeHead && !res.headersSent) {
          res.writeHead(502, { 'Content-Type': 'text/plain' });
          res.end('Proxy error: Could not connect to OWLCMS');
        } else if (res && typeof res.destroy === 'function') {
          res.destroy();
        }
      }
    }
  });

  const gated = (req, res, next) => {
    if (!isAllowedProxyRequest(req)) {
      res.statusCode = 403;
      res.setHeader('Content-Type', 'text/plain');
      res.end('Forbidden');
      return;
    }
    if (!currentOwlcmsTarget()) {
      res.statusCode = 503;
      res.setHeader('Content-Type', 'text/plain');
      res.setHeader('Retry-After', '5');
      res.end('OWLCMS proxy target unavailable; try again later');
      return;
    }
    return proxy(req, res, next);
  };

  gated.upgrade = (req, socket, head) => {
    if (!isAllowedProxyRequest(req, { upgrade: true })) {
      socket.write('HTTP/1.1 403 Forbidden\r\nConnection: close\r\nContent-Type: text/plain\r\nContent-Length: 9\r\n\r\nForbidden');
      socket.destroy();
      return;
    }
    if (!currentOwlcmsTarget()) {
      socket.write(
        'HTTP/1.1 503 Service Unavailable\r\nConnection: close\r\nContent-Type: text/plain\r\n' +
          'Retry-After: 5\r\nContent-Length: 48\r\n\r\nOWLCMS proxy target unavailable; try again later'
      );
      socket.destroy();
      return;
    }
    proxy.upgrade(req, socket, head);
  };

  return gated;
}

/**
 * Attach proxy to a Vite dev server
 * @param {Object} server - Vite server instance
 */
export function attachProxyToViteServer(server) {
  const proxyMiddleware = createOwlcmsProxyMiddleware();

  // Attach HTTP middleware
  server.middlewares.use('/proxy', proxyMiddleware);

  // Handle WebSocket upgrades for /proxy paths
  const httpServer = server.httpServer;
  if (httpServer) {
    // Add upgrade listener that only handles /proxy paths
    // Must be added BEFORE other upgrade listeners to handle first
    // Use 'prependListener' to ensure we get first shot at /proxy paths
    httpServer.prependListener('upgrade', (request, socket, head) => {
      const url = request.url || '';

      if (isProxyPath(url)) {
        // Mark as handled so other listeners skip it
        request._proxyHandled = true;
        proxyMiddleware.upgrade(request, socket, head);
      }
      // For non-proxy paths, do nothing - let other handlers process
    });

    console.log('[OWLCMS Proxy] WebSocket upgrade handler attached');
  }

  console.log('[OWLCMS Proxy] Attached to Vite dev server at /proxy');
}

/**
 * Get proxy middleware for production HTTP server
 * For use with start-with-ws.js
 */
export function getProxyMiddleware() {
  return createOwlcmsProxyMiddleware();
}
