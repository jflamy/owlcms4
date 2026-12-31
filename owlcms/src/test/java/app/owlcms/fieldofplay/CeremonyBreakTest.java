/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.fieldofplay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import com.google.common.eventbus.Subscribe;

import app.owlcms.audit.AuditActor;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.config.Config;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.tests.TestData;
import app.owlcms.tests.TestStartup;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.CeremonyType;
import app.owlcms.uievents.UIEvent;

/**
 * The medals of a finished session are given while the countdown of the next session is running. The medals and the
 * countdown are independent: neither the change of session nor the end of the countdown ends the medals, and the end of
 * the medals does not change the countdown.
 */
public class CeremonyBreakTest implements BreakController {

	/** when, and how, the announcer moves on to the next session */
	private enum Switch {
		BEFORE_CEREMONY,
		/** during the ceremony, with the Session menu, then the countdown is started */
		DURING_CEREMONY_MENU,
		/** during the ceremony, with the dialog shown when the countdown is started on a finished session */
		DURING_CEREMONY_PROMPT
	}

	private static final int COUNTDOWN = 600_000;

	private final List<UIEvent.CeremonyDone> ceremoniesDone = new CopyOnWriteArrayList<>();
	private FieldOfPlay fop;
	private Group finished;
	private Group next;

	@BeforeClass
	public static void setupTests() {
		TestStartup.init();
		JPAService.init(true, true);
		Config.initConfig();
	}

	@AfterClass
	public static void tearDownTests() {
		JPAService.close();
	}

	@Before
	public void finishFirstSession() {
		TestData.insertInitialData(2, true);
		JPAService.runInTransaction(em -> {
			this.finished = GroupRepository.doFindByName("A", em);
			this.next = GroupRepository.doFindByName("B", em);
			TestData.deleteAllLifters(em);
			TestData.insertSampleLifters(em, 2, this.finished, this.next, GroupRepository.doFindByName("C", em));
			return null;
		});
		AthleteRepository.resetParticipations(false, true);
		for (Athlete a : AthleteRepository.findAllByGroupAndWeighIn(this.finished, true)) {
			a.setValidation(false);
			a.setSnatch1ActualLift("60");
			a.setSnatch2ActualLift("61");
			a.setSnatch3ActualLift("62");
			a.setCleanJerk1ActualLift("80");
			a.setCleanJerk2ActualLift("81");
			a.setCleanJerk3ActualLift("82");
			AthleteRepository.save(a);
		}
		for (Athlete b : AthleteRepository.findAllByGroupAndWeighIn(this.next, true)) {
			b.setValidation(false);
			b.setSnatch1Declaration("55");
			b.setCleanJerk1Declaration("70");
			AthleteRepository.save(b);
		}
		this.fop = MockFieldOfPlay.createWithProductionTimers("A", this.finished,
		        AthleteRepository.findAllByGroupAndWeighIn(this.finished, true));
		assertEquals("the first session is finished", BreakType.GROUP_DONE, this.fop.getBreakType());
		this.fop.getUiEventBus().register(this);
	}

	@After
	public void stopTimers() {
		this.fop.getBreakTimer().stop();
		this.fop.getAthleteTimer().stop();
		this.fop.getUiEventBus().unregister(this);
	}

	@Subscribe
	public void onCeremonyDone(UIEvent.CeremonyDone e) {
		this.ceremoniesDone.add(e);
	}

	// ------------------------------- 1. normal case: countdown to the introduction, the medals end first

	@Test
	public void introductionCountdownOutlastsMedals() throws Exception {
		medalsDuringCountdown(Switch.BEFORE_CEREMONY, BreakType.BEFORE_INTRODUCTION);
		endMedals();
		assertCountdownRunning(BreakType.BEFORE_INTRODUCTION);

		countdownRunsOut();
		assertEquals("the introduction starts by itself", CeremonyType.INTRODUCTION, this.fop.getCeremonyType());
		assertEquals(BreakType.FIRST_SNATCH, this.fop.getBreakType());
		assertFalse("no countdown during the introduction", this.fop.getBreakTimer().isRunning());
	}

	// ------------------------------- 2 and 3. running late: countdown to the snatch, the medals end first

	@Test
	public void snatchCountdownOutlastsMedalsSwitchBefore() throws Exception {
		snatchCountdownOutlastsMedals(Switch.BEFORE_CEREMONY);
	}

	@Test
	public void snatchCountdownOutlastsMedalsSwitchDuringWithMenu() throws Exception {
		snatchCountdownOutlastsMedals(Switch.DURING_CEREMONY_MENU);
	}

	@Test
	public void snatchCountdownOutlastsMedalsSwitchDuringWithPrompt() throws Exception {
		snatchCountdownOutlastsMedals(Switch.DURING_CEREMONY_PROMPT);
	}

	private void snatchCountdownOutlastsMedals(Switch sessionSwitch) throws Exception {
		medalsDuringCountdown(sessionSwitch, BreakType.FIRST_SNATCH);
		endMedals();
		assertCountdownRunning(BreakType.FIRST_SNATCH);

		countdownRunsOut();
		assertReadyForFirstSnatch();
	}

	// ------------------------------- 4 and 5. same, but the countdown to the snatch runs out during the medals

	@Test
	public void medalsOutlastSnatchCountdownSwitchBefore() throws Exception {
		medalsOutlastSnatchCountdown(Switch.BEFORE_CEREMONY);
	}

	@Test
	public void medalsOutlastSnatchCountdownSwitchDuringWithMenu() throws Exception {
		medalsOutlastSnatchCountdown(Switch.DURING_CEREMONY_MENU);
	}

	@Test
	public void medalsOutlastSnatchCountdownSwitchDuringWithPrompt() throws Exception {
		medalsOutlastSnatchCountdown(Switch.DURING_CEREMONY_PROMPT);
	}

	private void medalsOutlastSnatchCountdown(Switch sessionSwitch) throws Exception {
		medalsDuringCountdown(sessionSwitch, BreakType.FIRST_SNATCH);
		countdownRunsOut();
		assertReadyForFirstSnatch();
		assertMedalsUnderWay("after the countdown has run out");

		endMedals();
		assertReadyForFirstSnatch();
	}

	// ------------------------------- medals of an earlier session during the clean and jerk break of the current one

	@Test
	public void cleanAndJerkBreakOutlastsMedals() throws Exception {
		snatchesDone();
		medalsDuringCountdown(Switch.BEFORE_CEREMONY, BreakType.FIRST_CJ);
		endMedals();
		assertCountdownRunning(BreakType.FIRST_CJ);

		countdownRunsOut();
		assertReadyToLift(3);
	}

	@Test
	public void medalsOutlastCleanAndJerkBreak() throws Exception {
		snatchesDone();
		medalsDuringCountdown(Switch.BEFORE_CEREMONY, BreakType.FIRST_CJ);
		countdownRunsOut();
		assertReadyToLift(3);
		assertMedalsUnderWay("after the break has run out");

		endMedals();
		assertReadyToLift(3);
	}

	private void snatchesDone() {
		for (Athlete b : AthleteRepository.findAllByGroupAndWeighIn(this.next, true)) {
			b.setValidation(false);
			b.setSnatch1ActualLift("55");
			b.setSnatch2ActualLift("56");
			b.setSnatch3ActualLift("57");
			AthleteRepository.save(b);
		}
	}

	// ------------------------------- introductions

	/** the athletes must be lined up first: only the announcer starts the introduction if the medals ran late */
	@Test
	public void introductionDoesNotStartByItselfWhenMedalsOutlastItsCountdown() throws Exception {
		medalsDuringCountdown(Switch.BEFORE_CEREMONY, BreakType.BEFORE_INTRODUCTION);
		countdownRunsOut();
		assertMedalsUnderWay("after the countdown has run out");
		assertWaitingForIntroduction();

		endMedals();
		assertWaitingForIntroduction();
	}

	@Test
	public void changeOfSessionWithPromptEndsIntroduction() throws Exception {
		this.fop.fopEventPost(new FOPEvent.CeremonyStarted(CeremonyType.INTRODUCTION, this.finished, null, this));
		this.fop.switchGroupAndApply(this.next, this, AuditActor.system(), false,
		        () -> this.fop.startCountdown(BreakType.BEFORE_INTRODUCTION, COUNTDOWN, this));
		assertCountdownRunning(BreakType.BEFORE_INTRODUCTION);
		assertNoCeremony(CeremonyType.INTRODUCTION);
	}

	// ------------------------------- steps

	/** the medals of the finished session are under way and the countdown of the next session is running */
	private void medalsDuringCountdown(Switch sessionSwitch, BreakType countdown) {
		switch (sessionSwitch) {
			case BEFORE_CEREMONY -> {
				this.fop.fopEventPost(new FOPEvent.SwitchGroup(this.next, this));
				this.fop.startCountdown(countdown, COUNTDOWN, this);
				startMedals();
			}
			case DURING_CEREMONY_MENU -> {
				startMedals();
				this.fop.fopEventPost(new FOPEvent.SwitchGroup(this.next, this));
				assertMedalsUnderWay("after the change of session");
				this.fop.startCountdown(countdown, COUNTDOWN, this);
			}
			case DURING_CEREMONY_PROMPT -> {
				startMedals();
				this.fop.switchGroupAndApply(this.next, this, AuditActor.system(), false,
				        () -> this.fop.startCountdown(countdown, COUNTDOWN, this));
			}
		}
		assertCountdownRunning(countdown);
		assertMedalsUnderWay("during the countdown");
	}

	private void startMedals() {
		this.fop.fopEventPost(new FOPEvent.CeremonyStarted(CeremonyType.MEDALS, this.finished, null, this));
		assertMedalsUnderWay("once started");
	}

	private void endMedals() throws InterruptedException {
		this.fop.fopEventPost(new FOPEvent.CeremonyDone(CeremonyType.MEDALS, this));
		assertNoCeremony(CeremonyType.MEDALS);
	}

	/** the ceremony is over */
	private void assertNoCeremony(CeremonyType ended) throws InterruptedException {
		assertNull("the ceremony is ended", this.fop.getCeremonyType());
		assertNull("no ceremony is left", this.fop.getActiveCeremony());
		// the displays that are switched by the event get it once
		long deadline = System.currentTimeMillis() + 3000;
		while (this.ceremoniesDone.isEmpty() && System.currentTimeMillis() < deadline) {
			Thread.sleep(10);
		}
		assertEquals("the displays are told once", List.of(ended),
		        this.ceremoniesDone.stream().map(UIEvent.CeremonyDone::getCeremonyType).toList());
	}

	/** what the timer does when it reaches zero */
	private void countdownRunsOut() {
		this.fop.getBreakTimer().stop();
		this.fop.fopEventPost(new FOPEvent.BreakDone(this.fop.getBreakType(), this));
	}

	private void assertMedalsUnderWay(String when) {
		assertEquals("medals under way " + when, CeremonyType.MEDALS, this.fop.getCeremonyType());
		assertEquals("medals of the finished session " + when, this.finished.getName(),
		        this.fop.getActiveCeremony().session().getName());
	}

	private void assertCountdownRunning(BreakType countdown) {
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(countdown, this.fop.getBreakType());
		assertTrue("the countdown is running", this.fop.getBreakTimer().isRunning());
		assertEquals(this.next.getName(), this.fop.getGroup().getName());
	}

	private void assertWaitingForIntroduction() {
		assertEquals(FOPState.BREAK, this.fop.getState());
		assertEquals(BreakType.FIRST_SNATCH, this.fop.getBreakType());
		assertFalse("no countdown", this.fop.getBreakTimer().isRunning());
	}

	private void assertReadyForFirstSnatch() {
		assertReadyToLift(0);
	}

	private void assertReadyToLift(int attemptsDone) {
		assertEquals(FOPState.CURRENT_ATHLETE_DISPLAYED, this.fop.getState());
		assertFalse("the countdown is over", this.fop.getBreakTimer().isRunning());
		assertEquals("an athlete of the next session is called", this.next.getName(),
		        this.fop.getCurAthlete().getGroup().getName());
		assertEquals(attemptsDone, this.fop.getCurAthlete().getAttemptsDone().intValue());
	}
}
