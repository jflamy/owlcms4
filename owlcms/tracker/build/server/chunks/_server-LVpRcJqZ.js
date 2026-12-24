import { j as json } from './index-Djsj11qr.js';
import { c as competitionHub } from './index-In2huVvy.js';
import 'events';
import 'path';
import 'fs';
import 'adm-zip';
import 'url';
import 'ws';

async function GET({ url }) {
  const fopName = url.searchParams.get("fop") || "A";
  try {
    const currentAthlete = competitionHub.getCurrentAthlete({ fopName });
    const nextAthlete = competitionHub.getNextAthlete({ fopName });
    const previousAthlete = competitionHub.getPreviousAthlete({ fopName });
    return json({
      success: true,
      fop: fopName,
      currentAthlete,
      nextAthlete,
      previousAthlete,
      timestamp: Date.now()
    });
  } catch (error) {
    console.error("[API] Error testing athlete getters:", error);
    return json(
      {
        success: false,
        error: error.message
      },
      { status: 500 }
    );
  }
}

export { GET };
//# sourceMappingURL=_server-LVpRcJqZ.js.map
