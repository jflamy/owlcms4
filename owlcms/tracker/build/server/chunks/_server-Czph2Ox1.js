import { j as json } from './index-Djsj11qr.js';
import { L as LEARNING_MODE } from './learning-mode-DMKxO9Xy.js';
import 'fs';
import 'path';

async function POST({ request }) {
  try {
    console.log("[CONFIG] Received config upload from OWLCMS");
    if (LEARNING_MODE) {
      console.log("Config upload received in learning mode");
    }
    return json({
      success: true,
      message: "Configuration received",
      timestamp: Date.now(),
      learningMode: LEARNING_MODE
    }, { status: 200 });
  } catch (err) {
    console.error("❌ Config upload error:", err);
    return json({
      error: "internal_error",
      message: err.message,
      timestamp: Date.now(),
      learningMode: LEARNING_MODE
    }, { status: 500 });
  }
}

export { POST };
//# sourceMappingURL=_server-Czph2Ox1.js.map
