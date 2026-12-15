package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.Test;
import org.junit.experimental.categories.Category;

import app.owlcms.audit.AuditActor;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.platform.Platform;
import app.owlcms.data.platform.PlatformRepository;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.MockFieldOfPlay;
import app.owlcms.init.TestFopRegistry;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Jury size on the competition and the platforms, and its publication to the jury pages and devices.
 */
@Category(SlowCategory.class)
public class JurySizeConfigurationTest extends JuryReviewFixture {

	// ---------------------------------------------------------------- configuration

	@Test
	public void jurySizeFourWithVideoUsesThePanelProcedure() {
		assertEquals(4, this.fop.getJurySize());
		assertTrue(this.fop.isFourMemberJury());
		assertTrue(this.fop.isPanelProcedure());
		this.fop.setJurySize(3);
		assertFalse(this.fop.isFourMemberJury());
		assertFalse(this.fop.isPanelProcedure());
	}

	@Test
	public void jurySizeChangeIsAFopEventThatTheJuryPagesFollow() {
		Object page = new Object();
		post(new FOPEvent.JurySizeChange(page, 3));
		assertEquals(3, this.fop.getJurySize());
		assertFalse(this.fop.isPanelProcedure());
		assertTrue("the jury pages are told", this.recorder.await(this.recorder.jurySizeChanges,
		        e -> e.getOrigin() == page));
	}

	@Test
	public void juryControlJurySizeChangePublishesExactPlatformJurySize() throws Exception {
		Integer originalGlobal = Competition.getCurrent().getJurySize();
		Platform platform = PlatformRepository.findAll().get(0);
		Integer originalPlatformSize = platform.getJurySize();
		Map<String, FieldOfPlay> registry = new LinkedHashMap<>();
		Map<String, FieldOfPlay> previousFops = TestFopRegistry.replace(registry);
		try {
			Competition.getCurrent().setJurySize(5);
			List<RecordingMqttMonitor> created = new ArrayList<>();
			FieldOfPlay testFop = MockFieldOfPlay.createWithMqttMonitor(platform, f -> {
				RecordingMqttMonitor monitor = new RecordingMqttMonitor(f.getName(), f);
				created.add(monitor);
				return monitor;
			});
			RecordingMqttMonitor monitor = created.get(0);
			Recorder uiRecorder = new Recorder();
			testFop.getUiEventBus().register(uiRecorder);

			registry.put(testFop.getName(), testFop);

			Object page = new Object();
			testFop.fopEventPost(new FOPEvent.JurySizeChange(page, 3));

			assertEquals(3, testFop.getJurySize());
			assertTrue("the jury pages are told", uiRecorder.await(uiRecorder.jurySizeChanges,
			        e -> e.getOrigin() == page));
			assertEquals("Jury Control change publishes the MQTT config", 1, monitor.published.size());
			PublishedMqttMessage msg = monitor.published.get(0);
			assertEquals("owlcms/fop/config", msg.topic());
			JsonNode json = new ObjectMapper().readTree(msg.payload());
			assertEquals("jurySize is the competition upper bound", 5, json.get("jurySize").asInt());
			assertEquals(platform.getName(), json.get("platforms").get(0).asString());
			JsonNode info = json.get("platformInfo").get(0);
			assertEquals(platform.getName(), info.get("name").asString());
			assertEquals("platformInfo carries the exact platform jury size", 3, info.get("jurySize").asInt());
		} finally {
			platform.setJurySize(originalPlatformSize);
			PlatformRepository.saveJurySize(platform);
			Competition.getCurrent().setJurySize(originalGlobal);
			TestFopRegistry.replace(previousFops);
		}
	}

	@Test
	public void competitionJurySizeIsUpperBoundForPlatformsAndPublishedOnce() throws Exception {
		Integer originalGlobal = Competition.getCurrent().getJurySize();
		// two platforms with distinct names: the fixture platforms can share a name
		Platform p1 = new Platform("RED");
		Platform p2 = new Platform("WHITE");
		JPAService.runInTransaction(em -> {
			em.persist(p1);
			em.persist(p2);
			return null;
		});
		Map<String, FieldOfPlay> registry = new LinkedHashMap<>();
		Map<String, FieldOfPlay> previousFops = TestFopRegistry.replace(registry);
		try {
			Competition.getCurrent().setJurySize(3);
			p1.setJurySize(5);
			PlatformRepository.saveJurySize(p1);
			p2.setJurySize(0);
			PlatformRepository.saveJurySize(p2);

			List<PublishedMqttMessage> allPublished = new CopyOnWriteArrayList<>();
			FieldOfPlay fop1 = MockFieldOfPlay.createWithMqttMonitor(p1,
			        f -> new RecordingMqttMonitor(f.getName(), f, allPublished));
			FieldOfPlay fop2 = MockFieldOfPlay.createWithMqttMonitor(p2,
			        f -> new RecordingMqttMonitor(f.getName(), f, allPublished));
			Recorder rec1 = new Recorder();
			Recorder rec2 = new Recorder();
			fop1.getUiEventBus().register(rec1);
			fop2.getUiEventBus().register(rec2);

			registry.put(fop1.getName(), fop1);
			registry.put(fop2.getName(), fop2);

			assertEquals("the competition size caps the platform's own size", 3, fop1.getJurySize());

			Competition.getCurrent().setJurySize(4);
			assertTrue("Competition.setJurySize must not publish MQTT config before save", allPublished.isEmpty());

			Object origin = new Object();
			FieldOfPlay.notifyCompetitionJurySizeChanged(origin, AuditActor.system());

			assertEquals("MQTT config is published once for a competition change", 1, allPublished.size());
			JsonNode json = new ObjectMapper().readTree(allPublished.get(0).payload());
			assertEquals("owlcms/fop/config", allPublished.get(0).topic());
			assertEquals(4, json.get("jurySize").asInt());
			assertEquals(List.of("RED", "WHITE"), new ObjectMapper().convertValue(json.get("platforms"),
			        new TypeReference<List<String>>() {
			        }));
			Map<String, Integer> sizes = platformInfoSizes(json);
			assertEquals(List.of("RED", "WHITE"), new ArrayList<>(sizes.keySet()));
			assertEquals("capped by the competition size", Integer.valueOf(4), sizes.get("RED"));
			assertEquals(Integer.valueOf(0), sizes.get("WHITE"));
			assertEquals(4, fop1.getJurySize());
			assertEquals(0, fop2.getJurySize());
			assertEquals("the platform keeps its own setting", Integer.valueOf(5), p1.getJurySize());
			assertTrue("capped platform gets JurySizeChanged", rec1.await(rec1.jurySizeChanges,
			        e -> e.getOrigin() == origin));

			// Platform 2 returns to inheriting the competition default; global change updates its UI and publishes once
			p2.setJurySize(null);
			PlatformRepository.saveJurySize(p2);
			allPublished.clear();
			Competition.getCurrent().setJurySize(5);
			Object secondOrigin = new Object();
			FieldOfPlay.notifyCompetitionJurySizeChanged(secondOrigin, AuditActor.system());

			assertEquals(1, allPublished.size());
			JsonNode second = new ObjectMapper().readTree(allPublished.get(0).payload());
			assertEquals(5, second.get("jurySize").asInt());
			sizes = platformInfoSizes(second);
			assertEquals(Integer.valueOf(5), sizes.get("RED"));
			assertEquals(Integer.valueOf(5), sizes.get("WHITE"));
			assertEquals(5, fop1.getJurySize());
			assertEquals(5, fop2.getJurySize());
			assertTrue("inheriting platform gets JurySizeChanged", rec2.await(rec2.jurySizeChanges,
			        e -> e.getOrigin() == secondOrigin));
		} finally {
			JPAService.runInTransaction(em -> {
				em.remove(em.find(Platform.class, p1.getId()));
				em.remove(em.find(Platform.class, p2.getId()));
				return null;
			});
			Competition.getCurrent().setJurySize(originalGlobal);
			TestFopRegistry.replace(previousFops);
		}
	}

	@Test
	public void competitionAndPlatformAcceptJurySizeFour() {
		Integer original = Competition.getCurrent().getJurySize();
		try {
			Competition.getCurrent().setJurySize(4);
			assertEquals(Integer.valueOf(4), Competition.getCurrent().getJurySize());
			Platform platform = new Platform();
			platform.setJurySize(4);
			assertEquals(Integer.valueOf(4), platform.getJurySize());
		} finally {
			Competition.getCurrent().setJurySize(original);
		}
	}
}
