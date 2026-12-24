import { j as json } from './index-Djsj11qr.js';
import { c as competitionHub } from './index-In2huVvy.js';
import 'events';
import 'path';
import 'fs';
import 'adm-zip';
import 'url';
import 'ws';

async function POST({ request }) {
  try {
    console.log("[Config] Received config upload from OWLCMS");
    const result = competitionHub.handleConfig({
      received: true,
      timestamp: Date.now()
    });
    if (result.accepted) {
      return json({
        success: true,
        message: "Configuration received",
        timestamp: Date.now()
      }, { status: 200 });
    } else {
      return json({
        error: "config_error",
        message: "Failed to process configuration",
        timestamp: Date.now()
      }, { status: 500 });
    }
  } catch (err) {
    console.error("[Config] Error:", err);
    return json({
      error: "internal_error",
      message: err.message,
      timestamp: Date.now()
    }, { status: 500 });
  }
}
async function GET() {
  return json({
    status: "config_endpoint_ready",
    timestamp: Date.now()
  });
}

export { GET, POST };
//# sourceMappingURL=_server-DgisXHN0.js.map
