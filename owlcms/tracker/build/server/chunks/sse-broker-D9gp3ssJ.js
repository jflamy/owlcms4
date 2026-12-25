import { competitionHub as competitionHub$1, logger } from '@owlcms/tracker-core';

const competitionHub = /* @__PURE__ */ Object.freeze(/* @__PURE__ */ Object.defineProperty({
  __proto__: null,
  competitionHub: competitionHub$1
}, Symbol.toStringTag, { value: "Module" }));
const SCOREBOARD_CLIENT_IDLE_MS = 30 * 60 * 1e3;
const IDLE_REAPER_INTERVAL_MS = 60 * 1e3;
class SSEBroker {
  constructor() {
    this.clients = /* @__PURE__ */ new Set();
    this.hubListenersAttached = false;
    this.reaperInterval = null;
  }
  startIdleReaper() {
    if (this.reaperInterval) return;
    this.reaperInterval = setInterval(() => this.reapIdleClients(), IDLE_REAPER_INTERVAL_MS);
    if (typeof this.reaperInterval.unref === "function") {
      this.reaperInterval.unref();
    }
  }
  /**
   * Attach listeners to competition hub (called once on first client)
   */
  attachHubListeners() {
    if (this.hubListenersAttached) return;
    logger.debug("[SSE Broker] Attaching hub event listeners");
    competitionHub$1.on("protocol_error", (eventData) => {
      this.broadcast({
        type: "protocol_error",
        reason: eventData?.reason || "Protocol error",
        received: eventData?.received || null,
        minimum: eventData?.minimum || null,
        source: eventData?.source || null,
        timestamp: eventData?.timestamp || Date.now()
      });
    });
    competitionHub$1.on("protocol_ok", (eventData) => {
      this.broadcast({
        type: "protocol_ok",
        timestamp: eventData?.timestamp || Date.now()
      });
    });
    competitionHub$1.on("fop_update", (eventData) => {
      this.broadcast({
        type: "fop_update",
        fop: eventData.fop,
        data: eventData.data,
        timestamp: eventData.timestamp
      });
    });
    competitionHub$1.on("timer", (eventData) => {
      this.broadcast({
        type: "timer",
        fop: eventData.fop,
        timer: eventData.timer,
        breakTimer: eventData.breakTimer,
        displayMode: eventData.displayMode,
        decisionBlock: eventData.decisionBlock,
        timestamp: eventData.timestamp
      });
    });
    competitionHub$1.on("decision", (eventData) => {
      this.broadcast({
        type: "decision",
        fop: eventData.fop,
        data: eventData.data,
        decision: eventData.decision,
        displayMode: eventData.displayMode,
        decisionBlock: eventData.decisionBlock,
        timestamp: eventData.timestamp
      });
    });
    competitionHub$1.on("competition_initialized", (eventData) => {
      this.broadcast({
        type: "competition_initialized",
        payload: eventData.payload,
        timestamp: eventData.timestamp
      });
    });
    competitionHub$1.on("hub_ready_broadcast", (eventData) => {
      logger.debug("[SSE Broker] hub_ready_broadcast received, broadcasting to", this.clients.size, "clients");
      this.broadcast({
        type: "hub_ready",
        message: eventData.message,
        timestamp: eventData.timestamp
      });
    });
    competitionHub$1.on("waiting", (eventData) => {
      this.broadcast({
        type: "waiting",
        message: eventData.message,
        timestamp: eventData.timestamp
      });
    });
    this.hubListenersAttached = true;
  }
  /**
   * Register an external event source (e.g., OBS controller)
   * @param {EventEmitter} emitter - EventEmitter that emits events
   * @param {string} eventName - Event name to listen for
   */
  registerExternalSource(emitter, eventName) {
    emitter.on(eventName, (eventData) => {
      this.broadcast(eventData);
    });
  }
  /**
   * Register a new SSE client connection
   * @param {Function} sendFn - Function to send data to this client
   * @param {string} connectionId - Unique connection identifier
   * @param {string|null} fopName - FOP name to filter events (null = global events only)
   * @param {string[]|null} types - Optional list of event types to receive (null = all)
   * @param {Object} options - Optional client metadata
   * @param {string|null} options.clientId - Stable browser-tab id shared with /api/scoreboard
   * @param {Function|null} options.close - Function that closes this SSE stream
   * @returns {Function} Unregister function
   */
  registerClient(sendFn, connectionId, fopName = null, types = null, options = {}) {
    if (!this.hubListenersAttached) {
      this.attachHubListeners();
    }
    this.startIdleReaper();
    const typeSet = Array.isArray(types) && types.length > 0 ? new Set(types) : null;
    const clientId = options?.clientId || null;
    const close = typeof options?.close === "function" ? options.close : null;
    const scoreboardType = options?.scoreboardType || null;
    if (clientId) {
      for (const existing of this.clients) {
        if (existing.clientId === clientId) {
          this.clients.delete(existing);
          if (typeof existing.close === "function") {
            try {
              existing.close();
            } catch {
            }
          }
        }
      }
    }
    const client = {
      send: sendFn,
      connectionId,
      clientId,
      fopName,
      scoreboardType,
      noExpiry: options?.noExpiry === true,
      types: typeSet,
      lastSeen: clientId ? Date.now() : null,
      close
    };
    this.clients.add(client);
    this.logScoreboardDistribution({ byFop: true });
    return () => {
      this.clients.delete(client);
      this.logScoreboardDistribution({ byFop: true });
    };
  }
  markSeen(clientId) {
    if (!clientId) return 0;
    const now = Date.now();
    let seen = 0;
    for (const client of this.clients) {
      if (client.clientId === clientId) {
        client.lastSeen = now;
        seen++;
      }
    }
    logger.debug(`[SSE Broker] markSeen clientId=${clientId} matched=${seen}`);
    return seen;
  }
  reapIdleClients() {
    if (this.clients.size === 0) return;
    const now = Date.now();
    for (const client of Array.from(this.clients)) {
      if (client.noExpiry || !client.clientId || !client.lastSeen) continue;
      const idleMs = now - client.lastSeen;
      if (idleMs < SCOREBOARD_CLIENT_IDLE_MS) continue;
      logger.info(`[SSE Broker] Reaping idle scoreboard client ${client.connectionId} (clientId=${client.clientId}, idleMs=${idleMs})`);
      if (client.close) {
        client.close();
      } else {
        this.clients.delete(client);
      }
    }
  }
  /**
   * Broadcast message to connected clients (optimized with FOP filtering)
   * Serializes JSON once and encodes once, then sends same bytes to matching clients
   * 
   * FOP Filtering Rules:
  * - message.fop is null (global event) → send to ALL clients
  * - message.fop is set → send to exact FOP subscribers and all-FOP subscribers ('*')
  * - client.fopName is null → only receives global events (message.fop is null)
   */
  broadcast(message) {
    if (this.clients.size === 0) return;
    const eventFop = message.fop || null;
    let jsonString;
    try {
      jsonString = JSON.stringify(message);
    } catch (error) {
      console.error("[SSE Broker] Failed to serialize message:", error.message);
      return;
    }
    const sseMessage = `data: ${jsonString}

`;
    const encoder = new TextEncoder();
    const encodedBytes = encoder.encode(sseMessage);
    for (const client of this.clients) {
      const isGlobalEvent = eventFop === null;
      const clientMatchesFop = client.fopName === eventFop;
      const clientWantsAllFops = client.fopName === "*";
      const clientWantsType = !client.types || client.types.has(message.type);
      if (clientWantsType && (isGlobalEvent || clientMatchesFop || clientWantsAllFops)) {
        try {
          client.send(encodedBytes);
        } catch (error) {
          logger.debug(`[SSE Broker] Error sending to client ${client.connectionId}:`, error.message);
          this.clients.delete(client);
        }
      }
    }
  }
  /**
   * Get watcher counts per scoreboard type (aggregated across languages/settings).
   * @param {Object} [options]
   * @param {boolean} [options.byFop=false] - When true, slice each scoreboard by FOP:
   *   returns { [scoreboardType]: { total, fops: { [fopName]: count } } }.
   *   When false (default), returns the flat { [scoreboardType]: count } map.
   * @returns {Object}
   */
  getScoreboardStats({ byFop = false } = {}) {
    if (!byFop) {
      const counts = {};
      for (const client of this.clients) {
        const sb = client.scoreboardType || "other";
        counts[sb] = (counts[sb] || 0) + 1;
      }
      return counts;
    }
    const sliced = {};
    for (const client of this.clients) {
      const sb = client.scoreboardType || "other";
      const fop = client.fopName || "global";
      if (!sliced[sb]) {
        sliced[sb] = { total: 0, fops: {} };
      }
      sliced[sb].total += 1;
      sliced[sb].fops[fop] = (sliced[sb].fops[fop] || 0) + 1;
    }
    return sliced;
  }
  /**
   * Log the number of active connections to each scoreboard.
   * @param {Object} [options]
   * @param {boolean} [options.byFop=false] - When true, also break each scoreboard down by FOP.
   */
  logScoreboardDistribution({ byFop = false } = {}) {
    const total = this.clients.size;
    if (byFop) {
      const sliced = this.getScoreboardStats({ byFop: true });
      const parts2 = [];
      for (const [sb, { fops }] of Object.entries(sliced).sort(([a], [b]) => a.localeCompare(b))) {
        for (const [fop, count] of Object.entries(fops).sort(([a], [b]) => a.localeCompare(b))) {
          parts2.push(`${sb}/${fop}=${count}`);
        }
      }
      logger.info(`[Scoreboards] watchers: ${parts2.join(", ") || "none"} (total=${total})`);
      return;
    }
    const counts = this.getScoreboardStats();
    const parts = Object.entries(counts).sort(([a], [b]) => a.localeCompare(b)).map(([sb, count]) => `${sb}=${count}`);
    logger.info(`[Scoreboards] watchers: ${parts.join(", ") || "none"} (total=${total})`);
  }
  getActiveClientCount() {
    return this.clients.size;
  }
  /**
   * Get metrics object
   */
  getMetrics() {
    return {
      activeClients: this.clients.size
    };
  }
}
if (!globalThis.__sseBroker) {
  globalThis.__sseBroker = new SSEBroker();
} else {
  Object.setPrototypeOf(globalThis.__sseBroker, SSEBroker.prototype);
  globalThis.__sseBroker.reaperInterval ??= null;
}
const sseBroker = globalThis.__sseBroker;

export { competitionHub as c, sseBroker as s };
//# sourceMappingURL=sse-broker-D9gp3ssJ.js.map
