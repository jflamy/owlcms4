import { j as json } from './index-Djsj11qr.js';
import { c as competitionHub } from './index-In2huVvy.js';
import { c as captureMessage, L as LEARNING_MODE } from './learning-mode-DMKxO9Xy.js';
import 'events';
import 'path';
import 'fs';
import 'adm-zip';
import 'url';
import 'ws';

function extractEmbeddedDatabase(envelope = {}) {
  if (!envelope || typeof envelope !== "object") {
    return { hasDatabase: false };
  }
  if (!Object.prototype.hasOwnProperty.call(envelope, "database")) {
    return { hasDatabase: false };
  }
  const parsedDatabase = envelope.database;
  if (!parsedDatabase || typeof parsedDatabase !== "object") {
    console.error("[EmbeddedDatabase] Database field must be a nested object, got:", typeof parsedDatabase);
    return { hasDatabase: false };
  }
  const checksum = envelope.databaseChecksum || envelope.checksum || parsedDatabase.databaseChecksum || null;
  const payload = { ...parsedDatabase };
  if (checksum && !payload.databaseChecksum) {
    payload.databaseChecksum = checksum;
  }
  delete envelope.database;
  return {
    hasDatabase: true,
    payload,
    checksum
  };
}
async function POST({ request }) {
  try {
    const rawBody = await request.text();
    console.log("[DATABASE] ===== RAW PAYLOAD DEBUG =====");
    console.log(`[DATABASE] Content-Type: ${request.headers.get("content-type") || "not set"}`);
    console.log(`[DATABASE] Body length: ${rawBody.length} bytes`);
    console.log(`[DATABASE] First 100 chars: ${rawBody.substring(0, 100)}`);
    console.log("[DATABASE] ============================");
    let params;
    const contentType = request.headers.get("content-type") || "";
    if (contentType.includes("application/json") || rawBody.trim().startsWith("{")) {
      try {
        params = JSON.parse(rawBody);
        console.log(`[DATABASE] Received JSON data | Size: ${Math.round(rawBody.length / 1024)}KB`);
      } catch (parseErr) {
        console.error("[DATABASE] Failed to parse JSON:", parseErr.message);
        return json({
          error: "invalid_json",
          message: "Request body is not valid JSON",
          timestamp: Date.now()
        }, { status: 400 });
      }
    } else {
      const formData = new URLSearchParams(rawBody);
      params = Object.fromEntries(formData);
      console.log(`[DATABASE] Received form data | Size: ${Math.round(rawBody.length / 1024)}KB`);
    }
    captureMessage(params, rawBody, "database");
    const embeddedDatabase = extractEmbeddedDatabase(params);
    if (embeddedDatabase.error) {
      return json({
        error: "invalid_database_payload",
        message: "Failed to parse embedded database payload",
        timestamp: Date.now(),
        learningMode: LEARNING_MODE
      }, { status: 400 });
    }
    const payloadToProcess = embeddedDatabase.hasDatabase ? embeddedDatabase.payload : params;
    if (embeddedDatabase.hasDatabase) {
      console.log(`[DATABASE] Embedded database payload detected (checksum ${embeddedDatabase.checksum || "none"})`);
    }
    console.log(`[DATABASE] Fields available: ${Object.keys(params).length} total`);
    if (payloadToProcess.competitionName || payloadToProcess.config?.competitionName || payloadToProcess.competition?.competitionName) {
      const competitionName = payloadToProcess.competitionName || payloadToProcess.config?.competitionName || payloadToProcess.competition?.competitionName || payloadToProcess.competition?.name;
      if (competitionName) {
        console.log(`[DATABASE] Competition: ${competitionName}`);
      }
    }
    const result = competitionHub.handleFullCompetitionData(payloadToProcess);
    if (result.accepted) {
      console.log("Full competition data accepted and loaded");
      return json({
        success: true,
        message: "Full competition data loaded successfully",
        clientsNotified: competitionHub.getMetrics().activeClients,
        timestamp: Date.now(),
        learningMode: LEARNING_MODE
      }, { status: 200 });
    } else {
      console.log("Failed to process full competition data");
      return json({
        error: "processing_error",
        message: result.reason || "Unable to process full competition data",
        timestamp: Date.now(),
        learningMode: LEARNING_MODE
      }, { status: 500 });
    }
  } catch (err) {
    console.error("❌ Database update error:", err);
    return json({
      error: "internal_error",
      message: err.message,
      timestamp: Date.now(),
      learningMode: LEARNING_MODE
    }, { status: 500 });
  }
}

export { POST };
//# sourceMappingURL=_server-FK_TEZvZ.js.map
