/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.fieldofplay;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Timer;
import java.util.TimerTask;

import org.apache.commons.lang3.time.DurationFormatUtils;
import org.slf4j.LoggerFactory;

import app.owlcms.audit.AuditActor;
import app.owlcms.data.competition.Competition;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.CeremonyType;
import app.owlcms.uievents.UIEvent;
import app.owlcms.utils.LoggerUtils;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;

/**
 * Class ProxyBreakTimer. Relay timer instructions from {@link FieldOfPlay} to the actual timers
 * associated with each screen. Memorize the elapsed time and timer state.
 *
 * @author Jean-François Lamy
 */
/**
 * @author owlcms
 *
 */
public class ProxyBreakTimer implements IProxyTimer, IBreakTimer {

	private Integer breakDuration;
	private LocalDateTime end;
	private FieldOfPlay fop;
	private boolean indefinite;
	private long lastStop;
	final private Logger logger = (Logger) LoggerFactory.getLogger(ProxyBreakTimer.class);
	private Object origin;
	private boolean running = false;
	private long startMillis;
	private long stopMillis;
	private int timeRemaining;
	private int timeRemainingAtLastStop;
	private Timer serverTimer;

	{
		this.logger.setLevel(Level.INFO);
	}

	/**
	 * Instantiates a new break timer proxy.
	 *
	 * @param fop the fop
	 */
	public ProxyBreakTimer(FieldOfPlay fop) {
		this.setFop(fop);
	}

	@Override
	public void finalWarning(Object origin) {
		getFop().emitBreakFinalWarning();
	}

	/**
	 * @see app.owlcms.fieldofplay.IBreakTimer#getBreakDuration()
	 */
	@Override
	public Integer getBreakDuration() {
		return this.breakDuration;
	}

	public LocalDateTime getEnd() {
		return this.end;
	}

	public Object getOrigin() {
		return this.origin;
	}

	/**
	 * @see app.owlcms.fieldofplay.IProxyTimer#getTimeRemaining()
	 */
	@Override
	public int getTimeRemaining() {
		return this.timeRemaining;
	}

	/**
	 * @see app.owlcms.fieldofplay.IProxyTimer#getTimeRemainingAtLastStop()
	 */
	@Override
	public int getTimeRemainingAtLastStop() {
		return this.timeRemainingAtLastStop;
	}

	/**
	 * @see app.owlcms.fieldofplay.IProxyTimer#initialWarning(java.lang.Object)
	 */
	@Override
	public void initialWarning(Object origin) {
		getFop().emitBreakInitialWarning();
	}

	/**
	 * @return the indefinite
	 */
	@Override
	public boolean isIndefinite() {
		return this.indefinite;
	}

	/**
	 * @see app.owlcms.fieldofplay.IProxyTimer#isRunning()
	 */
	@Override
	public boolean isRunning() {
		return this.running;
	}

	/**
	 * Compute time elapsed since start.
	 */
	@Override
	public int liveTimeRemaining() {
		if (getEnd() != null) {
			int until = (int) LocalDateTime.now().until(getEnd(), ChronoUnit.MILLIS);
			this.logger.debug("liveTimeRemaining target {} {}",
			        until >= 0 ? DurationFormatUtils.formatDurationHMS(until) : until,
			        LoggerUtils.whereFrom());
			return until;
		} else if (isRunning()) {
			this.stopMillis = System.currentTimeMillis();
			long elapsed = this.stopMillis - this.startMillis;
			int tr = (int) (getTimeRemaining() - elapsed);
			this.logger.debug("liveTimeRemaining running {} {}",
			        tr >= 0 ? DurationFormatUtils.formatDurationHMS(tr) : tr,
			        LoggerUtils.whereFrom());
			return tr;
		} else {
			int tr = getTimeRemaining();
			this.logger.debug("liveTimeRemaining stopped {} {}",
			        tr >= 0 ? DurationFormatUtils.formatDurationHMS(tr) : tr,
			        LoggerUtils.whereFrom());
			return tr;
		}
	}

	/**
	 * @see app.owlcms.fieldofplay.IBreakTimer#setBreakDuration(java.lang.Integer)
	 */
	@Override
	public void setBreakDuration(Integer breakDuration) {
		this.breakDuration = breakDuration;
	}

	/**
	 * @see app.owlcms.fieldofplay.IBreakTimer#setEnd(java.time.LocalDateTime)
	 */
	@Override
	public void setEnd(LocalDateTime targetTime) {
		this.setIndefinite(false);
		// end != null overrides duration computation
		// logger.trace("setting end time = {} \n{}", targetTime, LoggerUtils.stackTrace());
		this.end = targetTime;
	}

	/**
	 * @param fop the fop to set
	 */
	@Override
	public void setFop(FieldOfPlay fop) {
		this.fop = fop;
	}

	/**
	 * @see app.owlcms.fieldofplay.IBreakTimer#setIndefinite()
	 */
	@Override
	public void setIndefinite() {
		CeremonyType ceremonyType = getFop().getCeremonyType();
		if (ceremonyType != null) {
			// we never start a timer for a ceremony
			return;
		}
		this.indefinite = true;
		// logger.debug("setting breaktimer indefinite = {} [{}]", indefinite, LoggerUtils.whereFrom());
		this.setTimeRemaining(0, false);
		this.setEnd(null);
		getFop().pushOutUIEvent(
		        new UIEvent.BreakSetTime(getFop().getBreakType(), getFop().getCountdownType(), getTimeRemaining(), null,
		                true, this, LoggerUtils.stackTrace(), getFop()));
		this.indefinite = true;
	}

	@Override
	public void setOrigin(Object origin) {
		this.origin = origin;
	}

	/**
	 * @see app.owlcms.fieldofplay.IProxyTimer#setTimeRemaining(int, boolean)
	 *
	 */
	@Override
	public void setTimeRemaining(int timeRemaining2, boolean indefinite) {
	// Debug-level trace: useful when diagnosing timer races, but noisy at INFO.
	this.logger.debug("ProxyBreakTimer.setTimeRemaining({},{}) called from {}", timeRemaining2, indefinite,
		LoggerUtils.whereFrom());
	this.setIndefinite(indefinite);
	this.timeRemaining = timeRemaining2;
	}

	/**
	 * @see app.owlcms.fieldofplay.IProxyTimer#start()
	 */
	@Override
	public void start() {
		BreakType breakType = getFop().getBreakType();
		// logger.debug("{}starting break with breakType = {} from={}", FieldOfPlay.getLoggingName(fop), breakType, LoggerUtils.whereFrom());
		if (breakType == null) {
			this.logger.error("null breaktype {}", LoggerUtils.stackTrace());
		}
		// CeremonyType ceremonyType = getFop().getCeremonyType();
	this.startMillis = System.currentTimeMillis();
	this.logger.debug("ProxyBreakTimer.start() scheduling startMillis={}, timeRemaining={} (indefinite={})", this.startMillis,
		this.timeRemaining, this.indefinite);

		Integer millisRemaining = getMillis();

		UIEvent.BreakStarted event = new UIEvent.BreakStarted(
		        millisRemaining, getOrigin(), false,
		        breakType,
		        getFop().getCountdownType(), LoggerUtils.stackTrace(), this.isIndefinite(), getFop());
		// logger.debug("posting {}", event);
		setRunning(true);
		getFop().pushOutUIEvent(event);
		getFop().resetBreakTimerWarningFlags();

		// if a break is running, need to stop it before starting another.
		if (this.serverTimer != null) {
			this.logger.debug("ProxyBreakTimer.start(): cancelling existing serverTimer");
			this.serverTimer.cancel();
		}
		this.serverTimer = new Timer();
		if (this.isIndefinite() || millisRemaining < 0) {
			this.logger.debug("ProxyBreakTimer.start(): not scheduling serverTimer (indefinite={} timeRemaining={})",
			        this.isIndefinite(), millisRemaining);
		} else {
			scheduleTask(nextMilestoneTime(millisRemaining), initialDelay(millisRemaining));
		}
	}

	private int initialDelay(int timeRemaining) {
		int nextMilestone = nextMilestoneTime(timeRemaining);
		return nextMilestone == 0 ? Math.max(timeRemaining, 0) : Math.max(timeRemaining - nextMilestone, 0);
	}

	private int nextMilestoneTime(int timeRemaining) {
		if (timeRemaining >= Competition.breakTimerInitialWarning) {
			return Competition.breakTimerInitialWarning;
		} else if (timeRemaining >= Competition.breakTimerFinalWarning) {
			return Competition.breakTimerFinalWarning;
		} else {
			return 0;
		}
	}

	private void scheduleTask(int timeRemaining, int delayMillis) {
		try {
			this.serverTimer.schedule(computeTask(timeRemaining), Math.max(delayMillis, 0));
		} catch (IllegalArgumentException e) {
			this.logger.debug("Timer schedule issue: {}", e.getMessage());
		}
	}

	/**
	 * @see app.owlcms.fieldofplay.IProxyTimer#start(int)
	 */
	@Override
	public void start(int timeRemaining) {
		// For break timer, just set time and call regular start
		this.timeRemaining = timeRemaining;
		start();
	}

	/**
	 * @see app.owlcms.fieldofplay.IProxyTimer#stop()
	 */
	@Override
	public void stop() {
		this.logger.debug("ProxyBreakTimer.stop() called (running={})", isRunning());
		if (isRunning()) {
			computeTimeRemaining();
		}
		setRunning(false);
		this.timeRemainingAtLastStop = this.timeRemaining;
		this.timeRemainingAtLastStop = getTimeRemaining();
		if (this.serverTimer != null) {
			this.logger.debug("ProxyBreakTimer.stop(): cancelling serverTimer");
			this.serverTimer.cancel();
		}
		UIEvent.BreakPaused event = new UIEvent.BreakPaused(isIndefinite() ? null : getTimeRemaining(), getOrigin(),
				false,
				getFop().getBreakType(), getFop().getCountdownType(), getFop());

		getFop().pushOutUIEvent(event);
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see app.owlcms.fieldofplay.IProxyTimer#timeOut(java.lang.Object)
	 */
	@Override
	public void timeOver(Object origin) {
		// logger.debug("break {} {} timeover = {} [{}]", isRunning(), isIndefinite(), getTimeRemaining(),
		// LoggerUtils.whereFrom());
	this.logger.debug("ProxyBreakTimer.timeOver() called (running={}, indefinite={}, getTimeRemaining={} )", isRunning(), isIndefinite(), getTimeRemaining());
	if (isRunning() && !isIndefinite()) {
			long now = System.currentTimeMillis();
			if (now - this.lastStop > 1000) {
				// ignore rash of timers all signaling break over
				this.lastStop = System.currentTimeMillis();
				this.stop();
			} else {
				return;
			}
			// should emit sound at end of break
			// logger.debug("timeOver \n{}", LoggerUtils.whereFrom());
			getFop().emitBreakTimeOver();
			getFop().pushOutUIEvent(new UIEvent.BreakDone(origin, getFop().getBreakType(), getFop()));
			// the break timer ran out: the end is the system's, whatever page started the break
			FOPEvent.BreakDone breakDone = new FOPEvent.BreakDone(getFop().getBreakType(), origin);
			breakDone.setAuditActor(AuditActor.system());
			getFop().fopEventPost(breakDone);
		}
	}

	/**
	 * @return the fop
	 */
	FieldOfPlay getFop() {
		return this.fop;
	}

	private TimerTask computeTask(int timeRemaining2) {
		this.logger.debug("{}scheduling serverTimer break over {}", FieldOfPlay.getLoggingName(this.fop), this.timeRemaining);
		final int timeRemaining = timeRemaining2;
		if (timeRemaining == 0) {
			return new TimerTask() {
				@Override
				public void run() {
					ProxyBreakTimer.this.logger.debug("{}running break over", FieldOfPlay.getLoggingName(ProxyBreakTimer.this.fop));
					timeOver(this);
				}
			};
		} else if (timeRemaining == Competition.breakTimerFinalWarning) {
			return new TimerTask() {
				@Override
				public void run() {
					ProxyBreakTimer.this.logger.debug("{}running break final warning", FieldOfPlay.getLoggingName(ProxyBreakTimer.this.fop));
					finalWarning(this);
					scheduleTask(0, Competition.breakTimerFinalWarning);
				}
			};
		} else if (timeRemaining == Competition.breakTimerInitialWarning) {
			return new TimerTask() {
				@Override
				public void run() {
					ProxyBreakTimer.this.logger.debug("{}running break initial warning", FieldOfPlay.getLoggingName(ProxyBreakTimer.this.fop));
					initialWarning(this);
					scheduleTask(Competition.breakTimerFinalWarning,
					        Competition.breakTimerInitialWarning - Competition.breakTimerFinalWarning);
				}
			};
		} else {
			throw new RuntimeException("timeRemaining " + timeRemaining);
		}
	}

	/**
	 * Compute time elapsed since start and adjust time remaining accordingly.
	 */
	private int computeTimeRemaining() {
		if (getEnd() != null) {
			setTimeRemaining((int) LocalDateTime.now().until(getEnd(), ChronoUnit.MILLIS), false);
		} else {
			this.stopMillis = System.currentTimeMillis();
			long elapsed = this.stopMillis - this.startMillis;
			setTimeRemaining((int) (getTimeRemaining() - elapsed), false);
		}
		return getTimeRemaining();
	}

	private int getMillis() {
		return (int) (this.getEnd() != null ? LocalDateTime.now().until(getEnd(), ChronoUnit.MILLIS)
		        : getTimeRemaining());
	}

	private void setIndefinite(boolean indefinite) {
		// logger.debug("breakTimer setIndefinite {} {}",indefinite, LoggerUtils.whereFrom());
		this.indefinite = indefinite;
	}

	private void setRunning(boolean running) {
		this.running = running;
	}
}
