/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.fieldofplay;

import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.Gender;
import ch.qos.logback.classic.Logger;

public class LiftOrderReconstruction {

	final static String LINESEPARATOR = System.getProperty("line.separator");
	private TreeSet<LiftOrderInfo> pastOrder;

	public LiftOrderReconstruction(FieldOfPlay fop) {
		computePastOrder(fop.getLiftingOrder(), null);
	}

	/**
	 * @param fop
	 * @param gender if not null, only lifts by athletes of that gender are considered
	 */
	public LiftOrderReconstruction(FieldOfPlay fop, Gender gender) {
		computePastOrder(fop.getLiftingOrder(), gender);
	}

	/**
	 * Reconstruct the order of a session that is not on a platform.
	 *
	 * @param athletes the athletes of the session
	 * @param gender   if not null, only lifts by athletes of that gender are considered
	 */
	public LiftOrderReconstruction(List<Athlete> athletes, Gender gender) {
		computePastOrder(athletes, gender);
	}

	public LiftOrderInfo getLastLift() {
		if (this.pastOrder == null || this.pastOrder.isEmpty()) {
			return null;
		}
		return this.pastOrder.last();

	}

	public TreeSet<LiftOrderInfo> getPastOrder() {
		return this.pastOrder;
	}

	/**
	 * @param liftList
	 * @return ordered printout of lifters, one per line.
	 */
	public String shortDump() {
		StringBuffer sb = new StringBuffer();
		for (LiftOrderInfo ali : this.pastOrder) {
			sb.append(ali.toString());
			sb.append(LINESEPARATOR);
		}
		return sb.toString();
	}

	public void shortDump(String string, Logger logger) {
		// logger.trace("{}{}", OwlcmsSession.getFopLoggingName(), string);
		// for (LiftOrderInfo ali : this.pastOrder) {
		// logger.trace("{} {}", OwlcmsSession.getFopLoggingName(), ali.toString());
		// }
	}

	/**
	 * Reconstructed lifting order according to rules
	 *
	 * @param athletes
	 */
	private Collection<LiftOrderInfo> computePastOrder(List<Athlete> athletes, Gender gender) {
		this.pastOrder = new TreeSet<>();

		for (Athlete a : athletes) {
			if (gender != null && a.getGender() != gender) {
				continue;
			}
			for (int liftNo = 0; liftNo < 6; liftNo++) {
				LiftOrderInfo ali = new LiftOrderInfo();
				int w;
				switch (liftNo) {
					case 0:
						w = Math.abs(Athlete.zeroIfInvalid(a.getSnatch1ActualLift()));
						ali.setWeight(w);
						break;
					case 1:
						ali.setWeight(Math.abs(Athlete.zeroIfInvalid(a.getSnatch2ActualLift())));
						break;
					case 2:
						ali.setWeight(Math.abs(Athlete.zeroIfInvalid(a.getSnatch3ActualLift())));
						break;
					case 3:
						w = Math.abs(Athlete.zeroIfInvalid(a.getCleanJerk1ActualLift()));
						ali.setWeight(w);
						break;
					case 4:
						ali.setWeight(Math.abs(Athlete.zeroIfInvalid(a.getCleanJerk2ActualLift())));
						break;
					case 5:
						ali.setWeight(Math.abs(Athlete.zeroIfInvalid(a.getCleanJerk3ActualLift())));
						break;
				}
				ali.setAthlete(a);
				ali.setAttemptNo(liftNo + 1);
				ali.setProgression(a.getAttemptProgression(liftNo + 1));
				ali.setCumulativeProgression(a.getCumulativeAttemptProgression(liftNo + 1));
				ali.setStartNumber(a.getStartNumber());
				ali.setLotNumber(a.getLotNumber());

				if (ali.getWeight() > 0) {
					this.pastOrder.add(ali);
				}

			}
		}
		return this.pastOrder;
	}

}
