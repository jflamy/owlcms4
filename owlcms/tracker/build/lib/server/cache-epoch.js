// Global cache epoch used to force invalidation of scoreboard/plugin caches.
//
// Plugins typically cache processed data keyed by (fop + options + hub state version).
// A manual refresh should force recomputation even if the hub state version has not changed.
//
// Caches register themselves here so they can be cleared when the epoch bumps,
// preventing orphaned entries from accumulating in memory.

// The drop-in plugins have their own copy of this file: the state is common to all.
/** @type {{ epoch: number, caches: Set<Map<any, any>> }} */
const state = (globalThis.__trackerCacheEpoch ??= { epoch: 0, caches: new Set() });

export function getCacheEpoch() {
	return state.epoch;
}

/**
 * Register a cache Map to be cleared when epoch bumps.
 * Call this once per cache at module load time.
 * @param {Map<any, any>} cacheMap
 */
export function registerCache(cacheMap) {
	state.caches.add(cacheMap);
}

/**
 * Bump the epoch and clear all registered caches.
 * Returns the new epoch value.
 */
export function bumpCacheEpoch() {
	state.epoch += 1;
	let totalCleared = 0;
	for (const cache of state.caches) {
		totalCleared += cache.size;
		cache.clear();
	}
	if (totalCleared > 0) {
		console.log(`[CacheEpoch] Cleared ${totalCleared} entries from ${state.caches.size} caches`);
	}
	return state.epoch;
}
