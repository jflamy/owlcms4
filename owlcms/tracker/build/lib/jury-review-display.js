/**
 * Client side of the jury review (browser): a verdict goes away at its time without any message, so the page drops it
 * then and goes back to the current athlete it already has.
 */

import { writable } from 'svelte/store';

/**
 * @returns a store holding the review or verdict to show, null for the current athlete. Call set(review, offset) with
 *          each server update, offset being the server clock minus the browser clock, and stop() when the page goes away.
 */
export function createJuryReviewDisplay() {
	const { subscribe, set: setValue } = writable(null);
	let timeout = null;

	function set(review, serverClockOffsetMs = 0) {
		clearTimeout(timeout);
		const expiresAt = review?.expiresAt ?? null;
		const remaining = expiresAt === null ? null : expiresAt - (Date.now() + serverClockOffsetMs);
		if (!review || (remaining !== null && remaining <= 0)) {
			setValue(null);
			return;
		}
		setValue(review);
		if (remaining !== null) {
			timeout = setTimeout(() => setValue(null), remaining);
		}
	}

	function stop() {
		clearTimeout(timeout);
	}

	return { subscribe, set, stop };
}
