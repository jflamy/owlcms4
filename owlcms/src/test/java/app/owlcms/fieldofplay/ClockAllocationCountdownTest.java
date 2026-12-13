/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.fieldofplay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.competition.Competition;
import app.owlcms.tests.TestStartup;
import app.owlcms.uievents.UIEvent;

/**
 * The server countdown for each clock allocation: normal short (1:00), extra short (2:00), normal long (2:00) and extra
 * long (3:00). The countdown with the default allocation, as when no athlete has extra time, is in
 * {@link ProxyAthleteTimerTest}, which predates extra time and is unchanged.
 */
public class ClockAllocationCountdownTest {

    @BeforeClass
    public static void startUp() {
        TestStartup.init();
    }

    private ProxyAthleteTimer timer;
    private ClockAllocation clockAllocation;
    private int twoMinutes;
    private int oneMinute;
    private int initialWarning;
    private int finalWarning;
    private final CountDownLatch expired = new CountDownLatch(1);
    private final CountDownLatch stopped = new CountDownLatch(1);
    private final CountDownLatch warned = new CountDownLatch(1);
    private final AtomicInteger expiryCount = new AtomicInteger();
    private final AtomicInteger initialWarningCount = new AtomicInteger();
    private final AtomicLong initialWarningAt = new AtomicLong();
    private final AtomicInteger finalWarningCount = new AtomicInteger();

    @Before
    public void setUp() {
        twoMinutes = Competition.athleteTimerTwoMinutes;
        oneMinute = Competition.athleteTimerOneMinute;
        initialWarning = Competition.athleteTimerInitialWarning;
        finalWarning = Competition.athleteTimerFinalWarning;
        Competition.athleteTimerTwoMinutes = twoMinutes / 100;
        Competition.athleteTimerOneMinute = oneMinute / 100;
        Competition.athleteTimerInitialWarning = initialWarning / 100;
        Competition.athleteTimerFinalWarning = finalWarning / 100;

        FieldOfPlay fop = new FieldOfPlay() {
            @Override
            public boolean isEmitSoundsOnServer() {
                return false;
            }

            @Override
            public ClockAllocation getClockAllocation() {
                return clockAllocation;
            }

            @Override
            void emitInitialWarning() {
                initialWarningAt.compareAndSet(0L, System.currentTimeMillis());
                initialWarningCount.incrementAndGet();
            }

            @Override
            void emitFinalWarning() {
                finalWarningCount.incrementAndGet();
                warned.countDown();
            }

            @Override
            void emitTimeOver() {
                expiryCount.incrementAndGet();
                expired.countDown();
            }

            @Override
            public void fopEventPost(FOPEvent event) {
            }

            @Override
            public void pushOutUIEvent(UIEvent event) {
                if (event instanceof UIEvent.StopTime) {
                    stopped.countDown();
                }
            }
        };
        timer = new ProxyAthleteTimer(fop);
    }

    @After
    public void tearDown() {
        try {
            if (timer != null) {
                timer.stop();
            }
        } finally {
            Competition.athleteTimerTwoMinutes = twoMinutes;
            Competition.athleteTimerOneMinute = oneMinute;
            Competition.athleteTimerInitialWarning = initialWarning;
            Competition.athleteTimerFinalWarning = finalWarning;
        }
    }

    @Test
    public void normalShortClockHasNoInitialWarning() throws InterruptedException {
        clockAllocation = new ClockAllocation(false, false);
        assertEquals(Competition.athleteTimerOneMinute, clockAllocation.millis());
        assertCountdown(0);
    }

    @Test
    public void normalLongClockGivesTheInitialWarning() throws InterruptedException {
        clockAllocation = new ClockAllocation(true, false);
        assertEquals(Competition.athleteTimerTwoMinutes, clockAllocation.millis());
        assertCountdown(1);
    }

    @Test
    public void extraShortClockHasNoInitialWarning() throws InterruptedException {
        // as long as the normal long clock, but still a short clock
        clockAllocation = new ClockAllocation(false, true);
        assertEquals(Competition.athleteTimerTwoMinutes, clockAllocation.millis());
        assertCountdown(0);
    }

    @Test
    public void extraLongClockGivesTheInitialWarningAsSoonAfterTheStartAsTheNormalLongClock()
            throws InterruptedException {
        clockAllocation = new ClockAllocation(true, true);
        assertEquals(Competition.athleteTimerTwoMinutes + Competition.athleteTimerOneMinute, clockAllocation.millis());
        assertCountdown(1);
    }

    /**
     * Every clock gives the final warning once, expires once and stops. A long clock gives its initial warning as long
     * after the start as the normal long clock does, whatever its duration.
     */
    private void assertCountdown(int expectedInitialWarnings) throws InterruptedException {
        long start = System.currentTimeMillis();
        timer.start(clockAllocation.millis());
        assertTrue("final warning was not emitted", warned.await(3, TimeUnit.SECONDS));
        assertTrue("countdown did not expire", expired.await(3, TimeUnit.SECONDS));
        assertTrue("expired countdown did not stop", stopped.await(3, TimeUnit.SECONDS));
        assertEquals(expectedInitialWarnings, initialWarningCount.get());
        assertEquals(1, finalWarningCount.get());
        assertEquals(1, expiryCount.get());
        assertTrue(timer.getTimeRemainingAtLastStop() <= 0);
        if (expectedInitialWarnings > 0) {
            long warnedAfter = initialWarningAt.get() - start;
            int expected = Competition.athleteTimerTwoMinutes - Competition.athleteTimerInitialWarning;
            assertTrue("initial warning after " + warnedAfter + "ms, expected " + expected + "ms",
                    warnedAfter >= expected - 20 && warnedAfter < expected + Competition.athleteTimerOneMinute / 2);
        }
    }
}
