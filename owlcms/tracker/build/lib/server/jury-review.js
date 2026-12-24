/**
 * Jury review and verdict for the video displays (lower third, attempt bar) and the attempt board.
 *
 * Binds the tracker-core rule (OWLCMS LowerThirdReview) to the hub: the athlete under review, the review status, the
 * initial call and the re-vote, then the jury decision for a few seconds.
 */

import { competitionHub } from '../server/competition-hub.js';
import { getFlagUrl } from '../server/flag-resolver.js';
import { extractDecisionDisplayDefaults } from '../server/timer-decision-helpers.js';
import { buildJuryReview, buildJuryReviewLabels, formatJuryReview } from '@owlcms/tracker-core/utils';

function clean(value) {
	return String(value ?? '')
		.replace(/&ndash;/g, '\u2013')
		.replace(/&mdash;/g, '\u2014')
		.replace(/&nbsp;/g, ' ')
		.replace(/&amp;/g, '&');
}

/** the jury votes follow the OWLCMS "jury decisions on scoreboard" setting */
export function showJuryOnScoreboard(fopUpdate) {
	return extractDecisionDisplayDefaults(fopUpdate)?.juryDecisionsOnScoreboard === true;
}

/**
 * @returns {Object|null} the review or verdict to show instead of the current athlete, with its texts; null for the
 *          current athlete. A verdict goes away by itself at expiresAt (see createJuryReviewDisplay).
 */
export function getJuryReview(fopName, fopUpdate, { lang = 'en', showJury = showJuryOnScoreboard(fopUpdate) } = {}) {
	const review = buildJuryReview({
		fopUpdate,
		athletes: competitionHub.getSessionAthletes({ fopName }) || [],
		showJury
	});
	if (!review) return null;
	const labels = buildJuryReviewLabels(competitionHub.getTranslations({ locale: lang }) || {});
	const a = review.athlete;
	return {
		...review,
		texts: formatJuryReview(review, labels),
		athlete: {
			fullName: clean(a.fullName),
			teamName: clean(a.teamName),
			flagUrl: getFlagUrl(a.teamName),
			startNumber: a.startNumber ?? '',
			category: clean(a.category),
			sattempts: a.sattempts || [],
			cattempts: a.cattempts || [],
			snatchRank: a.snatchRank ?? '',
			cleanJerkRank: a.cleanJerkRank ?? '',
			total: a.total ?? '',
			totalRank: a.medalRank ?? a.totalRank ?? ''
		}
	};
}
