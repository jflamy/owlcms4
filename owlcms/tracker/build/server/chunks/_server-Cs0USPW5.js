import fs from 'fs';
import path from 'path';
import { r as revalidatedFileResponse } from './file-response-DNVAkpU1.js';
import { c as cacheFolder } from './folders-B3AsHicd.js';
import 'node:fs';
import 'node:crypto';
import 'node:fs/promises';
import 'node:stream';

const MIME_TYPES = {
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".jpeg": "image/jpeg",
  ".svg": "image/svg+xml",
  ".gif": "image/gif",
  ".webp": "image/webp"
};
async function GET({ params, request }) {
  try {
    const filename = params.filename;
    console.log(`[Flag Route] Requested: ${filename}`);
    if (filename.includes("..") || filename.includes("/")) {
      console.log(`[Flag Route] Security check failed: ${filename}`);
      return new Response("Not Found", { status: 404 });
    }
    const flagsDir = path.join(cacheFolder(), "flags");
    const filePath = path.join(flagsDir, filename);
    const resolvedPath = path.resolve(filePath);
    const resolvedDir = path.resolve(flagsDir);
    if (!resolvedPath.startsWith(resolvedDir)) {
      console.log(`[Flag Route] Path traversal blocked: ${resolvedPath}`);
      return new Response("Not Found", { status: 404 });
    }
    if (!fs.existsSync(filePath)) {
      console.log(`[Flag Route] File not found: ${filePath}`);
      return new Response("Not Found", { status: 404 });
    }
    const ext = path.extname(filename).toLowerCase();
    const mimeType = MIME_TYPES[ext] || "application/octet-stream";
    return await revalidatedFileResponse(filePath, { request, headers: { "Content-Type": mimeType } }) || new Response("Not Found", { status: 404 });
  } catch (error) {
    console.error("[Flag Route] Error serving flag:", error.message);
    return new Response("Server Error", { status: 500 });
  }
}

export { GET };
//# sourceMappingURL=_server-Cs0USPW5.js.map
