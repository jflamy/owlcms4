package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.TimeZone;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import app.owlcms.data.account.AccountToken;
import app.owlcms.data.account.UserAccount;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.config.Config;
import app.owlcms.data.group.Group;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.jpa.LocalDateTimeAttributeConverter;
import app.owlcms.data.jpa.LocalDateTimeTextMigration;

/**
 * Verifies that {@link LocalDateTimeAttributeConverter} persists all {@link LocalDateTime}
 * fields as fixed-width millisecond ISO-8601 text ({@code yyyy-MM-dd'T'HH:mm:ss.SSS})
 * independent of the JVM timezone, and that {@link LocalDateTimeTextMigration}
 * idempotently migrates legacy SQL TIMESTAMP columns across {@link Athlete},
 * {@link Group}, and {@link AccountToken}.
 */
public class LocalDateTimeTextMigrationTest {

	private static long nextId = 800_000L;

	@Before
	public void setUp() {
		TestStartup.init();
		JPAService.init(true, false);
		Config.initConfig();
	}

	@After
	public void tearDown() {
		dropLegacyColumnsIfPresent();
		JPAService.close();
	}

	@Test
	public void converterStoresIsoMillisTextAndIsTimezoneIndependent() {
		TimeZone original = TimeZone.getDefault();
		try {
			TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Honolulu"));

			LocalDateTime sn1 = LocalDateTime.of(2026, 3, 8, 2, 30, 15, 123_000_000); // DST gap in North America
			LocalDateTime cj3 = LocalDateTime.of(2026, 11, 1, 1, 45, 0, 0);
			LocalDateTime weighIn = LocalDateTime.of(2026, 7, 14, 8, 0, 0, 0);
			LocalDateTime compTime = LocalDateTime.of(2026, 7, 14, 10, 0, 5, 456_000_000);
			LocalDateTime tokenCreated = LocalDateTime.of(2026, 12, 6, 16, 13, 31, 789_000_000);

			Long athleteId = JPAService.runInTransaction(em -> {
				Athlete athlete = new Athlete();
				athlete.setId(++nextId);
				athlete.setFirstName("Iso");
				athlete.setLastName("Lifter");
				athlete.setSnatch1LiftTime(sn1);
				athlete.setCleanJerk3LiftTime(cj3);
				em.persist(athlete);
				return athlete.getId();
			});

			Long groupId = JPAService.runInTransaction(em -> {
				Group group = new Group();
				group.setId(++nextId);
				group.setName("M-ISO");
				group.setWeighInTime(weighIn);
				group.setCompetitionTime(compTime);
				em.persist(group);
				return group.getId();
			});

			String username = "iso_token_user_" + (++nextId);
			String tokenId = "tok-" + nextId;
			Long accountId = JPAService.runInTransaction(em -> {
				UserAccount account = new UserAccount();
				account.setUsername(username);
				account.getTokens().add(new AccountToken(tokenId, "hash-abc", tokenCreated));
				em.persist(account);
				return account.getId();
			});

			// Verify raw database values are fixed-width 23-char ISO-8601 millisecond strings
			JPAService.runInTransaction(em -> {
				Object[] athleteRaw = (Object[]) em
				        .createNativeQuery("SELECT isoSnatch1LiftTime, isoCleanJerk3LiftTime FROM Athlete WHERE id = ?")
				        .setParameter(1, athleteId)
				        .getSingleResult();
				assertEquals("2026-03-08T02:30:15.123", athleteRaw[0]);
				assertEquals("2026-11-01T01:45:00.000", athleteRaw[1]);

				Object[] groupRaw = (Object[]) em
				        .createNativeQuery("SELECT isoWeighInTime, isoCompetitionTime FROM CompetitionGroup WHERE id = ?")
				        .setParameter(1, groupId)
				        .getSingleResult();
				assertEquals("2026-07-14T08:00:00.000", groupRaw[0]);
				assertEquals("2026-07-14T10:00:05.456", groupRaw[1]);

				Object tokenRaw = em
				        .createNativeQuery("SELECT isoCreatedAt FROM UserAccount_tokens WHERE UserAccount_id = ? AND tokenId = ?")
				        .setParameter(1, accountId)
				        .setParameter(2, tokenId)
				        .getSingleResult();
				assertEquals("2026-12-06T16:13:31.789", tokenRaw);
				return null;
			});

			// Read back under a distant timezone and verify zero shift
			TimeZone.setDefault(TimeZone.getTimeZone("Europe/Moscow"));
			JPAService.runInTransaction(em -> {
				em.getEntityManagerFactory().getCache().evictAll();
				em.clear();

				Athlete loadedAthlete = em.find(Athlete.class, athleteId);
				assertNotNull(loadedAthlete);
				assertEquals(sn1, loadedAthlete.getSnatch1LiftTime());
				assertEquals(cj3, loadedAthlete.getCleanJerk3LiftTime());

				Group loadedGroup = em.find(Group.class, groupId);
				assertNotNull(loadedGroup);
				assertEquals(weighIn, loadedGroup.getWeighInTime());
				assertEquals(compTime, loadedGroup.getCompetitionTime());

				UserAccount loadedAccount = em.find(UserAccount.class, accountId);
				assertNotNull(loadedAccount);
				assertEquals(1, loadedAccount.getTokens().size());
				assertEquals(tokenCreated, loadedAccount.getTokens().iterator().next().getCreatedAt());
				return null;
			});
		} finally {
			TimeZone.setDefault(original);
		}
	}

	@Test
	public void migratesLegacyTimestampColumnsIntoIsoColumns() {
		addLegacyTimestampColumns();

		LocalDateTime legacySnatch = LocalDateTime.of(2025, 5, 10, 14, 22, 33, 250_000_000);
		LocalDateTime legacyWeighIn = LocalDateTime.of(2025, 5, 10, 12, 0, 0, 0);
		LocalDateTime legacyComp = LocalDateTime.of(2025, 5, 10, 14, 0, 0, 0);
		LocalDateTime legacyFirstSnatch = LocalDateTime.of(2025, 5, 10, 14, 5, 12, 500_000_000);
		LocalDateTime legacyTokenTime = LocalDateTime.of(2025, 5, 9, 19, 30, 45, 100_000_000);

		Long athleteId = JPAService.runInTransaction(em -> {
			Athlete athlete = new Athlete();
			athlete.setId(++nextId);
			athlete.setFirstName("Legacy");
			athlete.setLastName("Lifter");
			em.persist(athlete);
			em.flush();
			em.createNativeQuery("UPDATE Athlete SET snatch1LiftTime = ? WHERE id = ?")
			        .setParameter(1, Timestamp.valueOf(legacySnatch))
			        .setParameter(2, athlete.getId())
			        .executeUpdate();
			return athlete.getId();
		});

		Long groupId = JPAService.runInTransaction(em -> {
			Group group = new Group();
			group.setId(++nextId);
			group.setName("M-LEGACY");
			em.persist(group);
			em.flush();
			em.createNativeQuery("UPDATE CompetitionGroup SET weighInTime = ?, competitionTime = ?, firstSnatchTime = ? WHERE id = ?")
			        .setParameter(1, Timestamp.valueOf(legacyWeighIn))
			        .setParameter(2, Timestamp.valueOf(legacyComp))
			        .setParameter(3, Timestamp.valueOf(legacyFirstSnatch))
			        .setParameter(4, group.getId())
			        .executeUpdate();
			return group.getId();
		});

		String tokenId = "legacy-tok-" + (++nextId);
		Long accountId = JPAService.runInTransaction(em -> {
			UserAccount account = new UserAccount();
			account.setUsername("legacy_user_" + nextId);
			account.getTokens().add(new AccountToken(tokenId, "hash-legacy", null));
			em.persist(account);
			em.flush();
			em.createNativeQuery("UPDATE UserAccount_tokens SET createdAt = ? WHERE UserAccount_id = ? AND tokenId = ?")
			        .setParameter(1, Timestamp.valueOf(legacyTokenTime))
			        .setParameter(2, account.getId())
			        .setParameter(3, tokenId)
			        .executeUpdate();
			return account.getId();
		});

		runMigration();

		JPAService.runInTransaction(em -> {
			Athlete a = em.find(Athlete.class, athleteId);
			assertEquals(legacySnatch, a.getSnatch1LiftTime());

			Group g = em.find(Group.class, groupId);
			assertEquals(legacyWeighIn, g.getWeighInTime());
			assertEquals(legacyComp, g.getCompetitionTime());
			assertEquals(legacyFirstSnatch, g.getFirstSnatchTime());

			UserAccount u = em.find(UserAccount.class, accountId);
			assertEquals(legacyTokenTime, u.getTokens().iterator().next().getCreatedAt());
			return null;
		});
	}

	@Test
	public void preservesExistingIsoValuesAndIsIdempotent() {
		addLegacyTimestampColumns();

		LocalDateTime existingIso = LocalDateTime.of(2026, 6, 1, 9, 15, 0, 0);
		LocalDateTime olderLegacy = LocalDateTime.of(2020, 1, 1, 8, 0, 0, 0);

		Long groupId = JPAService.runInTransaction(em -> {
			Group group = new Group();
			group.setId(++nextId);
			group.setName("M-PRESERVE");
			group.setCompetitionTime(existingIso);
			em.persist(group);
			em.flush();
			em.createNativeQuery("UPDATE CompetitionGroup SET competitionTime = ? WHERE id = ?")
			        .setParameter(1, Timestamp.valueOf(olderLegacy))
			        .setParameter(2, group.getId())
			        .executeUpdate();
			return group.getId();
		});

		runMigration();
		runMigration();

		JPAService.runInTransaction(em -> {
			Group g = em.find(Group.class, groupId);
			assertEquals(existingIso, g.getCompetitionTime());
			return null;
		});
	}

	@Test
	public void succeedsOnFreshDatabaseWithoutLegacyColumns() {
		dropLegacyColumnsIfPresent();
		runMigration();
	}

	private static void addLegacyTimestampColumns() {
		JPAService.runInTransaction(em -> {
			em.createNativeQuery("ALTER TABLE Athlete ADD COLUMN IF NOT EXISTS snatch1LiftTime TIMESTAMP").executeUpdate();
			em.createNativeQuery("ALTER TABLE CompetitionGroup ADD COLUMN IF NOT EXISTS weighInTime TIMESTAMP").executeUpdate();
			em.createNativeQuery("ALTER TABLE CompetitionGroup ADD COLUMN IF NOT EXISTS competitionTime TIMESTAMP").executeUpdate();
			em.createNativeQuery("ALTER TABLE CompetitionGroup ADD COLUMN IF NOT EXISTS firstSnatchTime TIMESTAMP").executeUpdate();
			em.createNativeQuery("ALTER TABLE UserAccount_tokens ADD COLUMN IF NOT EXISTS createdAt TIMESTAMP").executeUpdate();
			return null;
		});
	}

	private static void dropLegacyColumnsIfPresent() {
		try {
			JPAService.runInTransaction(em -> {
				em.createNativeQuery("ALTER TABLE Athlete DROP COLUMN IF EXISTS snatch1LiftTime").executeUpdate();
				em.createNativeQuery("ALTER TABLE CompetitionGroup DROP COLUMN IF EXISTS weighInTime").executeUpdate();
				em.createNativeQuery("ALTER TABLE CompetitionGroup DROP COLUMN IF EXISTS competitionTime").executeUpdate();
				em.createNativeQuery("ALTER TABLE CompetitionGroup DROP COLUMN IF EXISTS firstSnatchTime").executeUpdate();
				em.createNativeQuery("ALTER TABLE UserAccount_tokens DROP COLUMN IF EXISTS createdAt").executeUpdate();
				return null;
			});
		} catch (Exception ignored) {
			// Best-effort cleanup
		}
	}

	private static void runMigration() {
		JPAService.runInTransaction(em -> {
			LocalDateTimeTextMigration.migrate(em);
			em.getEntityManagerFactory().getCache().evictAll();
			return null;
		});
	}
}
