/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.displays.scoreboard;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import com.google.common.eventbus.Subscribe;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;

import tools.jackson.databind.node.ArrayNode;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.config.FeatureSwitch;
import app.owlcms.i18n.Translator;
import app.owlcms.nui.lifting.UIEventProcessor;
import app.owlcms.uievents.JuryRejectionReasons;
import app.owlcms.uievents.UIEvent;
import app.owlcms.utils.JsonUtils;

/**
 * A lower third (video current athlete display) that shows the athlete under review, with the referee and jury lights
 * and the review status, instead of the current athlete while a decision, a jury review or a jury verdict is shown.
 *
 * <p>
 * Like the attempt board, the board is rebuilt from the platform as it stands ({@link LowerThirdReview}) on every event
 * that can change it, and published as a whole: a missed or late event cannot leave it wrong. Only the end of a verdict
 * happens without an event: the board refreshes itself then.
 * </p>
 */
@SuppressWarnings("serial")
public abstract class LowerThird extends Results {

	private static final ScheduledExecutorService REFRESH_SCHEDULER = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "lower-third-refresh");
		t.setDaemon(true);
		return t;
	});

	private ScheduledFuture<?> refresh;

	/** The lower thirds do not use the scoreboard's decision section. */
	@Override
	public boolean isDecisionSection() {
		return false;
	}

	/** Publish the whole board from the current platform state. */
	protected abstract void republish();

	/**
	 * @return the decision or review to show instead of the current athlete, null for the current athlete. When it
	 *         changes by itself (a verdict going away), a refresh is scheduled.
	 */
	protected LowerThirdReview currentReview() {
		LowerThirdReview review = LowerThirdReview.from(getFop(),
		        FeatureSwitch.JURY_DECISIONS_ON_SCOREBOARD.isEffective());
		scheduleRefresh(review != null ? review.refreshIn() : 0);
		return review;
	}

	/** @return the review or vote under way, as on the attempt board; empty for a verdict or a decision */
	protected static String statusText(LowerThirdReview review) {
		return review.statusKey() != null ? Translator.translate(review.statusKey()) : "";
	}

	/** @return the verdict as worded on the attempt board card, empty when there is none */
	protected static String verdictText(LowerThirdReview review) {
		if (review.verdict() == null) {
			return "";
		}
		if (review.verdict() && review.newRecord()) {
			return Translator.translate("Scoreboard.NewRecord");
		}
		return Translator.translate(review.verdict() ? "JuryDialog.GoodLiftLabel" : "JuryDialog.BadLiftLabel");
	}

	/** @return the reason for the verdict, empty when none is given */
	protected static String verdictRule(LowerThirdReview review) {
		String label = review.verdict() != null ? JuryRejectionReasons.label(review.reasonCode()) : null;
		return label != null ? label : "";
	}

	protected static ArrayNode lights(List<String> states) {
		ArrayNode array = JsonUtils.array();
		states.forEach(array::add);
		return array;
	}

	/** @return the weight of the lift shown */
	protected static Integer reviewedWeight(LowerThirdReview review) {
		Athlete athlete = review.athlete();
		Integer actual = athlete.getActualLiftOrNull(review.liftIndex() + 1);
		if (actual != null && actual != 0) {
			return Math.abs(actual);
		}
		return athlete.getNextAttemptRequestedWeight();
	}

	// ------------------------------------------------------------------------
	// Events that change the decision or review shown: rebuild and publish
	// ------------------------------------------------------------------------

	@Subscribe
	public void lowerThirdJuryNotification(UIEvent.JuryNotification e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, () -> publishJuryNotification(e));
	}

	/** A jury notification: a review, a verdict, or another interruption; one publish per notification. */
	protected void publishJuryNotification(UIEvent.JuryNotification e) {
		republish();
	}

	/** The verdict is published by {@link #publishJuryNotification}, with the athlete under review. */
	@Override
	protected void refreshAfterJuryDecision(UIEvent.JuryNotification e) {
	}

	@Subscribe
	public void lowerThirdPanelVoteCalled(UIEvent.PanelVoteCalled e) {
		refreshFrom(e);
	}

	@Subscribe
	public void lowerThirdPanelVoteUpdate(UIEvent.PanelVoteUpdate e) {
		refreshFrom(e);
	}

	@Subscribe
	public void lowerThirdJuryUpdate(UIEvent.JuryUpdate e) {
		refreshFrom(e);
	}

	@Subscribe
	public void lowerThirdJuryDisplayReset(UIEvent.JuryDisplayReset e) {
		refreshFrom(e);
	}

	@Subscribe
	public void lowerThirdReviewDisplayDone(UIEvent.ReviewDisplayDone e) {
		refreshFrom(e);
	}

	@Subscribe
	public void lowerThirdStartTime(UIEvent.StartTime e) {
		refreshFrom(e);
	}

	/** A referee decision: the board shows it with the athlete who lifted. */
	protected void forwardDecision(UIEvent.Decision e) {
		republish();
	}

	@Override
	protected void onDetach(DetachEvent detachEvent) {
		cancelRefresh();
		super.onDetach(detachEvent);
	}

	private void refreshFrom(UIEvent e) {
		UIEventProcessor.uiAccess(this, this.uiEventBus, e, this::republish);
	}

	private void scheduleRefresh(long delayMs) {
		cancelRefresh();
		if (delayMs <= 0) {
			return;
		}
		UI ui = getUI().orElse(null);
		if (ui == null) {
			return;
		}
		this.refresh = REFRESH_SCHEDULER.schedule(() -> {
			try {
				ui.access(this::republish);
			} catch (Exception ignored) {
				// UI detached: nothing to update.
			}
		}, delayMs + 50, TimeUnit.MILLISECONDS);
	}

	private void cancelRefresh() {
		if (this.refresh != null) {
			this.refresh.cancel(false);
			this.refresh = null;
		}
	}
}
