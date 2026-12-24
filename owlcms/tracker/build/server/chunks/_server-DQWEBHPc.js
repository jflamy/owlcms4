import { e as error } from './index-Djsj11qr.js';
import { join } from 'node:path';
import { g as getCelebrationsMediaDirectory } from './celebrations-media-BG8OEdnt.js';
import { f as fileResponse } from './file-response-nXWXQQWq.js';
import 'node:crypto';
import 'node:fs';
import 'node:fs/promises';
import 'node:stream';

const CLIP_FILENAMES = {
  "good-lift": "goodLift.mp4",
  "no-lift": "noLift.mp4",
  "new-record": "newRecord.mp4"
};
async function GET({ params, request }) {
  const directory = getCelebrationsMediaDirectory(params.source);
  const filename = CLIP_FILENAMES[params.clip];
  if (!directory || !filename) {
    throw error(404, "Celebrations media source is unavailable");
  }
  const response = await fileResponse(join(directory, filename), {
    request,
    headers: { "Cache-Control": "no-store", "Content-Type": "video/mp4" }
  });
  if (!response) {
    throw error(404, "Celebrations media clip is unavailable");
  }
  return response;
}

export { GET };
//# sourceMappingURL=_server-DQWEBHPc.js.map
