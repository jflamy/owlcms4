/**
 * Responses that send a file: streamed, whole or in part (browsers ask for parts of a video, with range requests), or
 * sent only when it is not the copy that the browser already has.
 */

import { createReadStream } from 'node:fs';
import { createHash } from 'node:crypto';
import { readFile, stat } from 'node:fs/promises';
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

/**
 * @param {string} filePath
 * @param {{ request: Request, headers: Record<string, string> }} context the request, for the part asked for, and the
 *        headers of the response, such as Content-Type
 * @returns {Promise<Response|null>} null when the file cannot be read
 */
export async function fileResponse(filePath, { request, headers }) {
	let fileSize;
	try {
		fileSize = (await stat(filePath)).size;
	} catch {
		return null;
	}

	const range = parseRange(request.headers.get('range'), fileSize);
	if (range === false) {
		return new Response(null, {
			status: 416,
			headers: { 'Content-Range': `bytes */${fileSize}` }
		});
	}

	const start = range?.start ?? 0;
	const end = range?.end ?? fileSize - 1;
	return new Response(Readable.toWeb(createReadStream(filePath, { start, end })), {
		status: range ? 206 : 200,
		headers: {
			...headers,
			'Accept-Ranges': 'bytes',
			'Content-Length': String(end - start + 1),
			...(range ? { 'Content-Range': `bytes ${start}-${end}/${fileSize}` } : {})
		}
	});
}

// path -> { mtimeMs, size, etag }: a file is read again for its fingerprint only after it was written again
const fingerprints = new Map();
const MAX_FINGERPRINTS = 5000;

/** whether an If-None-Match header has this fingerprint; a proxy can mark it as weak (W/) */
const isKnown = (header, etag) => Boolean(header) && header.split(',').some((value) => value.trim().replace(/^W\//, '') === etag);

/**
 * A file that can be replaced at any time under the same address, such as a flag when another competition is loaded.
 * The browser keeps its copy, and asks each time whether it is still good: the file is sent only if it is different.
 * The fingerprint is that of the contents, because owlcms sends all the files again, most of them unchanged.
 *
 * @param {string} filePath
 * @param {{ request: Request, headers: Record<string, string> }} context
 * @returns {Promise<Response|null>} null when the file cannot be read
 */
export async function revalidatedFileResponse(filePath, { request, headers }) {
	const browserHas = request.headers.get('if-none-match');
	try {
		const info = await stat(filePath);
		if (!info.isFile()) return null;
		const { mtimeMs, size } = info;

		let content = null;
		let known = fingerprints.get(filePath);
		if (known?.mtimeMs !== mtimeMs || known.size !== size) {
			content = await readFile(filePath);
			known = { mtimeMs, size, etag: `"${createHash('sha256').update(content).digest('base64url').slice(0, 22)}"` };
			if (fingerprints.size >= MAX_FINGERPRINTS) fingerprints.clear();
			fingerprints.set(filePath, known);
		}

		const caching = { 'Cache-Control': 'no-cache', ETag: known.etag };
		if (isKnown(browserHas, known.etag)) return new Response(null, { status: 304, headers: caching });
		return new Response(content ?? await readFile(filePath), { status: 200, headers: { ...headers, ...caching } });
	} catch (error) {
		// missing, or being replaced
		if (error.code) return null;
		throw error;
	}
}
