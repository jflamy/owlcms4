import { j as json } from './index-Djsj11qr.js';
import { c as competitionHub } from './index-In2huVvy.js';
import { s as sseBroker } from './sse-broker-brwpvwV-.js';
import 'events';
import 'path';
import 'fs';
import 'adm-zip';
import 'url';
import 'ws';

async function GET() {
  const state = competitionHub.getState();
  const activeClients = sseBroker.getActiveClientCount();
  const hubMetrics = competitionHub.getMetrics();
  return json({
    status: "ready",
    message: "Competition Hub is ready to receive OWLCMS messages",
    ready: true,
    hasCompetitionData: !!state,
    endpoints: {
      owlcms: {
        websocket: { path: "/ws", protocol: "WebSocket" },
        database: { path: "/database", methods: ["POST"] },
        configUpload: { path: "/config", methods: ["POST"] }
      },
      api: {
        clientLog: { path: "/api/client-log", methods: ["POST"] },
        clientStream: { path: "/api/client-stream", methods: ["GET"] },
        config: { path: "/api/config", methods: ["GET", "POST"] },
        generatePdf: { path: "/api/generate-pdf", methods: ["GET"] },
        health: { path: "/api/health", methods: ["GET"] },
        pluginAction: { path: "/api/plugin-action", methods: ["GET", "POST"] },
        refresh: { path: "/api/refresh", methods: ["GET", "POST"] },
        scoreboard: { path: "/api/scoreboard", methods: ["GET", "POST"] },
        status: { path: "/api/status", methods: ["GET"] },
        testAthleteGetters: { path: "/api/test-athlete-getters", methods: ["GET"] },
        celebrationsMedia: {
          path: "/api/celebrations-media/:source/:clip",
          methods: ["GET"]
        }
      }
    },
    metrics: {
      activeClients,
      messagesReceived: hubMetrics.messagesReceived,
      messagesBroadcast: hubMetrics.messagesBroadcast
    },
    timestamp: (/* @__PURE__ */ new Date()).toISOString()
  });
}

export { GET };
//# sourceMappingURL=_server-C9vJID21.js.map
