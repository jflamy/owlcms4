import { l as logger, c as competitionHub } from './index-In2huVvy.js';
import { s as sseBroker } from './sse-broker-brwpvwV-.js';
import 'events';
import 'path';
import 'fs';
import 'adm-zip';
import 'url';
import 'ws';

async function GET({ request, url }) {
  const connectionId = Math.random().toString(36).substr(2, 9);
  const language = url.searchParams.get("lang") || "en";
  const fopName = url.searchParams.get("fop") || null;
  const mode = url.searchParams.get("mode") || null;
  const clientId = url.searchParams.get("clientId") || null;
  const scoreboardType = url.searchParams.get("sb") || null;
  const noExpiry = url.searchParams.get("noExpiry") === "true";
  const modeLabel = mode ? `, mode: ${mode}` : "";
  logger.debug(`[SSE] New client connection: ${connectionId} (clientId: ${clientId || "none"}, language: ${language}, FOP: ${fopName || "global"}, scoreboard: ${scoreboardType || "none"}${modeLabel})`);
  const stream = new ReadableStream({
    start(controller) {
      const encoder = new TextEncoder();
      let isClosed = false;
      let unregisterClient = () => {
      };
      const send = (dataOrBytes) => {
        if (isClosed) {
          return;
        }
        try {
          if (dataOrBytes instanceof Uint8Array) {
            controller.enqueue(dataOrBytes);
          } else {
            const message = `data: ${JSON.stringify(dataOrBytes)}

`;
            controller.enqueue(encoder.encode(message));
          }
        } catch (error) {
          const errorMessage = error?.message || String(error);
          if (errorMessage.includes("already closed")) {
            logger.debug(`[SSE] ${connectionId}: Error sending message: ${errorMessage}`);
          } else {
            logger.warn(`[SSE] ${connectionId}: Error sending message: ${errorMessage}`);
          }
          cleanup();
        }
      };
      const cleanup = () => {
        if (isClosed) return;
        logger.debug(`[SSE] ${connectionId}: Cleaning up connection (clientId: ${clientId || "none"})`);
        isClosed = true;
        unregisterClient();
        try {
          controller.close();
        } catch (error) {
        }
      };
      let typeFilter = null;
      if (mode === "display") {
        typeFilter = ["display_command"];
      } else if (mode === "control") {
        typeFilter = ["display_state"];
      }
      unregisterClient = sseBroker.registerClient(send, connectionId, fopName, typeFilter, {
        clientId,
        scoreboardType,
        noExpiry,
        close: cleanup
      });
      request.signal.addEventListener("abort", cleanup);
      if (request.signal.aborted) {
        cleanup();
        return;
      }
      if (!mode) {
        const currentState = competitionHub.getState();
        if (currentState) {
          send({
            type: "state_update",
            data: currentState,
            timestamp: Date.now()
          });
        } else {
          send({
            type: "waiting",
            message: "No competition data available yet",
            timestamp: Date.now()
          });
        }
        const protocolError = typeof competitionHub.getProtocolError === "function" ? competitionHub.getProtocolError() : null;
        if (protocolError) {
          send({
            type: "protocol_error",
            reason: protocolError.reason,
            received: protocolError.received,
            minimum: protocolError.minimum,
            source: protocolError.source,
            timestamp: protocolError.timestamp || Date.now()
          });
        } else {
          send({
            type: "protocol_ok",
            timestamp: Date.now()
          });
        }
        if (competitionHub.isReady()) {
          send({
            type: "hub_ready",
            message: "Hub ready - reconnected with data available",
            timestamp: Date.now()
          });
        }
        const translations = competitionHub.getTranslations({ locale: language });
        if (translations && Object.keys(translations).length > 0) {
          send({
            type: "translations",
            locale: language,
            data: translations,
            keyCount: Object.keys(translations).length,
            timestamp: Date.now()
          });
        } else if (language !== "en") {
          const enTranslations = competitionHub.getTranslations({ locale: "en" });
          if (enTranslations && Object.keys(enTranslations).length > 0) {
            console.log(`[SSE] ${connectionId}: Language '${language}' not available, falling back to 'en'`);
            send({
              type: "translations",
              locale: "en",
              data: enTranslations,
              keyCount: Object.keys(enTranslations).length,
              timestamp: Date.now()
            });
          }
        }
      }
    }
  });
  return new Response(stream, {
    headers: {
      "Content-Type": "text/event-stream",
      "Cache-Control": "no-cache",
      "Connection": "keep-alive",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers": "Cache-Control"
    }
  });
}

export { GET };
//# sourceMappingURL=_server-l5PSU_hG.js.map
