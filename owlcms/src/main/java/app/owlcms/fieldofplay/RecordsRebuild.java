/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.fieldofplay;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import org.slf4j.LoggerFactory;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.records.RecordRepository;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.utils.LoggerUtils;
import ch.qos.logback.classic.Logger;

/**
 * Rebuilds the provisional records when a manual edit or a jury reversal changes a good lift: a lift that is no longer
 * good no longer holds the records it set, and a later lift may now hold them; a lift made good, or typed, may set
 * records that the next lifts must be assessed against. The lifts of the competition are replayed in chronological
 * order, one rebuild at a time, then every platform reloads its records and refreshes its displays.
 * <p>
 * A good lift committed on any platform while a rebuild runs may be missing from the results the rebuild read, and may
 * have been judged against records the rebuild has since changed (a platform keeps a copy of the records until the
 * rebuild reloads it). Such a lift sets {@link #goodLiftDuringRebuild}, and the rebuild runs again. The flag is
 * checked after every platform has reloaded its records: a decision and a reload hold the same platform lock, so a
 * lift committed after the reload was judged against the rebuilt records. Decisions never wait for a rebuild, and the
 * rebuild runs until a pass completes with no good lift: a rebuild much shorter than the time between good lifts
 * converges at once.
 */
public final class RecordsRebuild {

	private static final Logger logger = (Logger) LoggerFactory.getLogger(RecordsRebuild.class);

	/** consecutive passes interrupted by a good lift after which a warning is logged; the rebuild goes on */
	public static final int WARN_AFTER_PASSES = 3;

	/** set by every good lift committed; rebuilds are serialized, so one flag is enough */
	private static final AtomicBoolean goodLiftDuringRebuild = new AtomicBoolean();

	private static final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "records-rebuild");
		thread.setDaemon(true);
		return thread;
	});

	private RecordsRebuild() {
	}

	/**
	 * @return the six results of the athlete, as stored before or after a change
	 */
	public static Integer[] results(Athlete a) {
		Integer[] results = new Integer[6];
		for (int liftNo = 1; liftNo <= 6; liftNo++) {
			results[liftNo - 1] = a.getActualLiftOrNull(liftNo);
		}
		return results;
	}

	/**
	 * @return true if a good lift was changed, lost or gained: only good lifts set records
	 */
	public static boolean goodLiftChanged(Integer[] before, Integer[] after) {
		for (int i = 0; i < 6; i++) {
			Integer was = before[i];
			Integer now = after[i];
			boolean wasGood = was != null && was > 0;
			boolean nowGood = now != null && now > 0;
			if ((wasGood || nowGood) && !Objects.equals(was, now)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A good lift was committed and its records processed (referee decision, or jury reversal to good). Set
	 * unconditionally: whether a rebuild is running does not matter.
	 */
	public static void goodLiftCommitted() {
		goodLiftDuringRebuild.set(true);
	}

	/**
	 * Rebuild the records in the background.
	 *
	 * @param fop   the platform where the change was made, or null; it is refreshed even if it is not registered
	 * @param cause the change, for the log
	 * @return completed when the records are rebuilt and the platforms reloaded
	 */
	public static Future<?> request(FieldOfPlay fop, String cause) {
		return executor.submit(() -> rebuild(fop, cause));
	}

	/**
	 * Run rebuild passes until one completes without a good lift committed meanwhile.
	 *
	 * @param fop  the platform where the change was made, or null, for the log
	 * @param pass one pass: delete, read and replay, then reload every platform
	 * @return the number of passes run
	 */
	public static int runPasses(FieldOfPlay fop, Runnable pass) {
		int passNo = 0;
		while (true) {
			passNo++;
			goodLiftDuringRebuild.set(false);
			pass.run();
			if (!goodLiftDuringRebuild.get()) {
				return passNo;
			}
			if (passNo == WARN_AFTER_PASSES) {
				logger./**/warn("{}records rebuild: a good lift was committed during each of {} passes, the rebuild goes on until a pass completes without one",
				        FieldOfPlay.getLoggingName(fop), WARN_AFTER_PASSES);
			} else {
				logger.info("{}records rebuild pass {}: a good lift was committed meanwhile",
				        FieldOfPlay.getLoggingName(fop), passNo);
			}
		}
	}

	/**
	 * Run a records task that deletes and replays provisional records (records recompute, personal bests load) in
	 * sequence with the rebuilds, then reload every platform. A good lift committed meanwhile is caught by a rebuild.
	 *
	 * @param cause the task, for the log
	 * @param task  the task; if it fails, nothing is reloaded and the future completes with its exception
	 * @return completed with the task's result once the platforms are reloaded
	 */
	public static <T> CompletableFuture<T> inSequence(String cause, Supplier<T> task) {
		return CompletableFuture.supplyAsync(() -> {
			goodLiftDuringRebuild.set(false);
			T result = task.get();
			reloadPlatforms(null);
			if (goodLiftDuringRebuild.get()) {
				rebuild(null, "a good lift during the " + cause);
			}
			return result;
		}, executor);
	}

	/**
	 * Rebuild the records in the calling thread (FOP testing mode, where delays run at once).
	 */
	static void rebuildNow(FieldOfPlay fop, String cause) {
		rebuild(fop, cause);
	}

	private static void rebuild(FieldOfPlay fop, String cause) {
		long start = System.nanoTime();
		int passes = runPasses(fop, () -> rebuildPass(fop, cause));
		logger.info("{}records rebuilt after {} ({} ms, {} pass{})", FieldOfPlay.getLoggingName(fop), cause,
		        (System.nanoTime() - start) / 1_000_000, passes, passes > 1 ? "es" : "");
	}

	private static void rebuildPass(FieldOfPlay fop, String cause) {
		try {
			RecordRepository.recomputeNewRecordsDuringSession();
		} catch (RuntimeException e) {
			logger./**/warn("{}records rebuild after {} failed: {}", FieldOfPlay.getLoggingName(fop), cause,
			        e.toString());
			LoggerUtils.logError(logger, e);
		}
		reloadPlatforms(fop);
	}

	private static void reloadPlatforms(FieldOfPlay fop) {
		Set<FieldOfPlay> platforms = new LinkedHashSet<>();
		if (OwlcmsFactory.getFopByName() != null) {
			platforms.addAll(OwlcmsFactory.getFOPs());
		}
		if (fop != null) {
			platforms.add(fop);
		}
		for (FieldOfPlay platform : platforms) {
			try {
				platform.reloadRecords();
			} catch (RuntimeException e) {
				LoggerUtils.logError(logger, e);
			}
		}
	}
}
