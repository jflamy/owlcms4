package app.owlcms.nui.shared;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.Duration;
import java.time.LocalDateTime;

import org.junit.Test;

public class BreakManagementTest {

	private final LocalDateTime now = LocalDateTime.of(2026, 1, 10, 9, 0, 0, 500_000_000);

	@Test
	public void noScheduledTimeKeepsDefault() {
		assertNull(BreakManagement.lateIntroductionDuration(null, this.now));
	}

	@Test
	public void enoughTimeKeepsTarget() {
		assertNull(BreakManagement.lateIntroductionDuration(this.now.plusMinutes(10), this.now));
		assertNull(BreakManagement.lateIntroductionDuration(this.now.plusMinutes(5), this.now));
	}

	@Test
	public void littleTimeLeftIsRoundedUpToTheMinute() {
		assertEquals(Duration.ofMinutes(5),
		        BreakManagement.lateIntroductionDuration(this.now.plusSeconds(299), this.now));
		assertEquals(Duration.ofMinutes(3),
		        BreakManagement.lateIntroductionDuration(this.now.plusSeconds(121), this.now));
		assertEquals(Duration.ofMinutes(2),
		        BreakManagement.lateIntroductionDuration(this.now.plusMinutes(2), this.now));
		assertEquals(Duration.ofMinutes(1),
		        BreakManagement.lateIntroductionDuration(this.now.plusNanos(1_000_000), this.now));
	}

	@Test
	public void lateGivesZero() {
		assertEquals(Duration.ZERO, BreakManagement.lateIntroductionDuration(this.now, this.now));
		assertEquals(Duration.ZERO,
		        BreakManagement.lateIntroductionDuration(this.now.minusMinutes(20), this.now));
	}
}
