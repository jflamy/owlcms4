/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/

package app.owlcms.nui.results;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.slf4j.LoggerFactory;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;

import app.owlcms.apputils.NotificationUtils;
import app.owlcms.data.competition.Competition;
import app.owlcms.i18n.Translator;
import ch.qos.logback.classic.Logger;

/**
 * "Recompute Ranks" button shared by the results pages. The ranks are recomputed on a worker thread; the session lock
 * is only taken to show the outcome and refresh the page.
 */
public class RecomputeRanksButton {

	private static final Logger logger = (Logger) LoggerFactory.getLogger(RecomputeRanksButton.class);

	private RecomputeRanksButton() {
	}

	/**
	 * Call on the UI thread.
	 *
	 * @param owner   the page to refresh; the refresh is skipped once the page is no longer attached
	 * @param refresh refreshes the page's grid; runs inside {@code ui.access}
	 */
	public static Button create(Component owner, Runnable refresh) {
		Button button = new Button(Translator.translate("RecomputeRanks"), VaadinIcon.REFRESH.create(),
		        e -> start(owner, e.getSource(), refresh));
		button.getElement().setAttribute("title", Translator.translate("RecomputeRanks"));
		button.getElement().setAttribute("theme", "secondary contrast small icon");
		return button;
	}

	private static void start(Component owner, Button button, Runnable refresh) {
		UI ui = button.getUI().orElse(null);
		if (ui == null) {
			return;
		}
		button.setEnabled(false);
		Notification toast = NotificationUtils.workingToast(Translator.translate("Recomputing"));
		long t0 = System.currentTimeMillis();
		Competition.recomputeAllAthleteRanksAsync().whenComplete((ignored, error) -> {
			long t1 = System.currentTimeMillis();
			// the failure itself is logged by recomputeAllAthleteRanksAsync
			String occurredAt = error != null
			        ? LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"))
			        : null;
			if (!ui.isAttached()) {
				return;
			}
			try {
				ui.access(() -> {
					try {
						if (error != null) {
							NotificationUtils.centeredError(Translator.translate("Error.UnexpectedAt", occurredAt));
						} else if (owner.isAttached()) {
							refresh.run();
							long t2 = System.currentTimeMillis();
							logger.info("RecomputeRanks button recompute={}ms refresh={}ms total={}ms",
							        t1 - t0, t2 - t1, t2 - t0);
						}
					} finally {
						toast.close();
						button.setEnabled(true);
					}
				});
			} catch (UIDetachedException ignored2) {
				// The UI detached after the attachment check; there is nothing left to update.
			}
		});
	}
}
