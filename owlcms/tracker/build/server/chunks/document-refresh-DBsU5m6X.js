import { c as competitionHub, l as logger } from './index-In2huVvy.js';

async function refreshResourcesForDocuments(requires = [], timeoutMs = 1e4) {
  if (typeof competitionHub.refreshResources !== "function") {
    logger.warn("[Documents] tracker-core does not support resource refresh; continuing with cached state");
    return false;
  }
  const resources = ["database", ...requires];
  logger.debug(`[Documents] Requesting fresh resources from OWLCMS: ${resources.join(", ")}`);
  const { sent, timedOut } = await competitionHub.refreshResources(resources, { timeoutMs });
  if (!sent) {
    logger.warn("[Documents] No OWLCMS connection; continuing with cached state");
    return false;
  }
  if (timedOut.length > 0) {
    logger.warn(`[Documents] Timed out after ${timeoutMs}ms waiting for ${timedOut.join(", ")}; continuing with cached state`);
    return false;
  }
  logger.debug("[Documents] Resources refreshed");
  return true;
}

export { refreshResourcesForDocuments as r };
//# sourceMappingURL=document-refresh-DBsU5m6X.js.map
