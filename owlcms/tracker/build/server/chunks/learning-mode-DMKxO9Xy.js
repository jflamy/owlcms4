import { writeFileSync, mkdirSync } from 'fs';
import { join } from 'path';

const LEARNING_MODE = process.env.LEARNING_MODE === "true";
const SAMPLES_DIR = "samples";
if (LEARNING_MODE) {
  try {
    mkdirSync(SAMPLES_DIR, { recursive: true });
  } catch (err) {
    console.error("Failed to create samples directory:", err);
  }
}
function detectMessageType(formData) {
  if (formData.uiEvent) {
    const event = formData.uiEvent.toLowerCase();
    if (event.includes("timer_start") || event.includes("start_timer")) return "TIMER_START";
    if (event.includes("timer_stop") || event.includes("stop_timer")) return "TIMER_STOP";
    if (event.includes("timer")) return "TIMER";
    if (event.includes("decision") || event.includes("lift_result")) return "DECISION";
    if (event.includes("good") || event.includes("no_lift")) return "DECISION";
    if (event.includes("lifting_order") || event.includes("order")) return "LIFTING_ORDER";
    if (event.includes("ranking") || event.includes("rank")) return "RANKING";
    if (event.includes("athlete_update")) return "ATHLETE_UPDATE";
    if (event.includes("full_state") || event.includes("competition_state")) return "FULL_STATE";
    return event.toUpperCase();
  }
  if (formData.decision || formData.liftResult) return "DECISION";
  if (formData.timeRemaining || formData.timerDuration) return "TIMER";
  if (formData.liftingOrder || formData.nextLifter) return "LIFTING_ORDER";
  if (formData.rankings || formData.rank) return "RANKING";
  if (formData.athletes && Array.isArray(formData.athletes)) return "FULL_STATE";
  return "UPDATE";
}
function captureMessage(formData, rawBody, endpoint = "", overrideType = "") {
  if (!LEARNING_MODE) return;
  try {
    const now = /* @__PURE__ */ new Date();
    const year = now.getFullYear();
    const month = String(now.getMonth() + 1).padStart(2, "0");
    const day = String(now.getDate()).padStart(2, "0");
    const hours = String(now.getHours()).padStart(2, "0");
    const minutes = String(now.getMinutes()).padStart(2, "0");
    const seconds = String(now.getSeconds()).padStart(2, "0");
    const ms = String(now.getMilliseconds()).padStart(3, "0");
    const timestamp = `${year}-${month}-${day}T${hours}-${minutes}-${seconds}-${ms}`;
    const messageType = overrideType || detectMessageType(formData);
    const endpointPrefix = endpoint ? `${endpoint.toUpperCase()}-` : "";
    const filename = `${timestamp}-${endpointPrefix}${messageType}.json`;
    const filepath = join(SAMPLES_DIR, filename);
    const malformedKeys = Object.keys(formData).filter((k) => k.length > 100 || k.includes("\r\n") || k.includes('{"'));
    if (malformedKeys.length > 0) {
      console.log("");
      console.log("⚠️  ================================ WARNING ================================");
      console.log("⚠️  MALFORMED DATA RECEIVED FROM BACKEND!");
      console.log("⚠️  The entire JSON payload is being sent as a field NAME, not field VALUE.");
      console.log("⚠️  This indicates the Java backend is incorrectly encoding the POST data.");
      console.log(`⚠️  Malformed field names detected: ${malformedKeys.length}`);
      console.log(`⚠️  Example (truncated): ${malformedKeys[0].substring(0, 80)}...`);
      console.log("⚠️  ========================================================================");
      console.log("");
    }
    writeFileSync(filepath, JSON.stringify(formData, null, 2));
    if (process.env.LEARNING_MODE_DEBUG === "true") {
      console.log(`📝 Captured ${endpointPrefix}${messageType}: ${filename} (${rawBody.length} bytes)`);
      console.log(`📊 Message type: ${endpointPrefix}${messageType}`);
      const fieldNames = Object.keys(formData).filter((k) => k !== "fullCompetitionData").filter((k) => k.length < 100 && !k.includes("\r\n") && !k.includes('{"')).slice(0, 15);
      if (fieldNames.length > 0) {
        console.log(`📊 Message fields: ${fieldNames.join(", ")}${Object.keys(formData).length > 15 ? "..." : ""}`);
      }
    }
    if (formData.fop) console.log(`🏋️  FOP: ${formData.fop}`);
    if (formData.uiEvent) console.log(`🎯 UI Event: ${formData.uiEvent}`);
  } catch (err) {
    console.error("❌ Failed to capture message:", err);
  }
}

export { LEARNING_MODE as L, captureMessage as c };
//# sourceMappingURL=learning-mode-DMKxO9Xy.js.map
