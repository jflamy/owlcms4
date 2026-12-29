import { createReadStream } from 'node:fs';
import { createHash } from 'node:crypto';
import { stat, readFile } from 'node:fs/promises';
import { Readable } from 'node:stream';

function parseRange(rangeHeader, fileSize) {
  if (!rangeHeader) return null;
  const match = /^bytes=(\d*)-(\d*)$/.exec(rangeHeader);
  if (!match) return false;
  const [, startValue, endValue] = match;
  if (!startValue && !endValue) return false;
  let start;
  let end;
  if (startValue) {
    start = Number(startValue);
    end = endValue ? Number(endValue) : fileSize - 1;
  } else {
    const suffixLength = Number(endValue);
    start = Math.max(0, fileSize - suffixLength);
    end = fileSize - 1;
  }
  if (!Number.isInteger(start) || !Number.isInteger(end) || start < 0 || start >= fileSize || end < start) {
    return false;
  }
  return { start, end: Math.min(end, fileSize - 1) };
}
async function fileResponse(filePath, { request, headers }) {
  let fileSize;
  try {
    fileSize = (await stat(filePath)).size;
  } catch {
    return null;
  }
  const range = parseRange(request.headers.get("range"), fileSize);
  if (range === false) {
    return new Response(null, {
      status: 416,
      headers: { "Content-Range": `bytes */${fileSize}` }
    });
  }
  const start = range?.start ?? 0;
  const end = range?.end ?? fileSize - 1;
  return new Response(Readable.toWeb(createReadStream(filePath, { start, end })), {
    status: range ? 206 : 200,
    headers: {
      ...headers,
      "Accept-Ranges": "bytes",
      "Content-Length": String(end - start + 1),
      ...range ? { "Content-Range": `bytes ${start}-${end}/${fileSize}` } : {}
    }
  });
}
const fingerprints = /* @__PURE__ */ new Map();
const MAX_FINGERPRINTS = 5e3;
const isKnown = (header, etag) => Boolean(header) && header.split(",").some((value) => value.trim().replace(/^W\//, "") === etag);
async function revalidatedFileResponse(filePath, { request, headers }) {
  const browserHas = request.headers.get("if-none-match");
  try {
    const info = await stat(filePath);
    if (!info.isFile()) return null;
    const { mtimeMs, size } = info;
    let content = null;
    let known = fingerprints.get(filePath);
    if (known?.mtimeMs !== mtimeMs || known.size !== size) {
      content = await readFile(filePath);
      known = { mtimeMs, size, etag: `"${createHash("sha256").update(content).digest("base64url").slice(0, 22)}"` };
      if (fingerprints.size >= MAX_FINGERPRINTS) fingerprints.clear();
      fingerprints.set(filePath, known);
    }
    const caching = { "Cache-Control": "no-cache", ETag: known.etag };
    if (isKnown(browserHas, known.etag)) return new Response(null, { status: 304, headers: caching });
    return new Response(content ?? await readFile(filePath), { status: 200, headers: { ...headers, ...caching } });
  } catch (error) {
    if (error.code) return null;
    throw error;
  }
}

export { fileResponse as f, revalidatedFileResponse as r };
//# sourceMappingURL=file-response-DNVAkpU1.js.map
