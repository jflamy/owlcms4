import { j as json } from './index-Djsj11qr.js';
import { competitionHub } from '@owlcms/tracker-core';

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
//# sourceMappingURL=_server-C4TPwIP7.js.map
