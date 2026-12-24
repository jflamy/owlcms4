/**
 * A response that streams a file, whole or in part. Browsers ask for parts of a video (range requests).
 */

import { createReadStream } from 'node:fs';
import { stat } from 'node:fs/promises';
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
