import { writable } from 'svelte/store';
import { browser } from '$app/environment';

/** Matches OWLCMS OwlcmsLayout.COLOR_SCHEME_KEY. */
export const COLOR_SCHEME_KEY = 'owlcms.colorScheme';

/** @type {import('svelte/store').Writable<'light' | 'dark'>} */
export const colorScheme = writable('dark');

/**
 * Initialize color scheme from localStorage (defaults to 'dark').
 * Call from onMount() in any Lumo-styled page.
 */
export function initColorScheme() {
	if (!browser) return 'dark';
	try {
		const stored = window.localStorage.getItem(COLOR_SCHEME_KEY);
		const scheme = stored === 'light' ? 'light' : 'dark';
		colorScheme.set(scheme);
		return scheme;
	} catch {
		return 'dark';
	}
}

/**
 * Set and persist the color scheme ('light' | 'dark').
 * @param {'light' | 'dark'} scheme
 */
export function setColorScheme(scheme) {
	const next = scheme === 'light' ? 'light' : 'dark';
	colorScheme.set(next);
	if (browser) {
		try {
			window.localStorage.setItem(COLOR_SCHEME_KEY, next);
		} catch {
			// Ignore storage errors (private browsing, quota, etc.)
		}
	}
}

/**
 * Toggle between 'light' and 'dark' color schemes.
 */
export function toggleColorScheme() {
	let current = 'dark';
	const unsubscribe = colorScheme.subscribe((value) => {
		current = value;
	});
	unsubscribe();
	setColorScheme(current === 'dark' ? 'light' : 'dark');
}
