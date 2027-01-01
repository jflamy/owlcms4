/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.monitors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.agegroup.AgeGroup;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.category.Category;
import app.owlcms.data.config.Config;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.fieldofplay.CountdownType;
import app.owlcms.fieldofplay.FOPEvent;
import app.owlcms.fieldofplay.FOPState;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.fieldofplay.MockFieldOfPlay;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.tests.MockCountdownTimer;
import app.owlcms.tests.TestData;
import app.owlcms.tests.TestStartup;
import app.owlcms.uievents.BreakType;
import app.owlcms.uievents.CeremonyType;
import app.owlcms.uievents.UIEvent;

/** What the tracker is told about the medals that the announcer selects. */
public class CeremonyForwardingTest {

	private FieldOfPlay fop;
	private Group session;
	private Category category;
	private WebSocketEventForwarder forwarder;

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
	public void setupPlatform() throws Exception {
		TestData.insertInitialData(2, true);
		this.session = GroupRepository.findByName("A");
		this.category = AthleteRepository.findAll().stream().map(a -> a.getCategory()).filter(c -> c != null)
		        .findFirst().orElseThrow();
		this.fop = MockFieldOfPlay.create(List.of(), new MockCountdownTimer(), new MockCountdownTimer());
		OwlcmsSession.setFop(this.fop);
		this.fop.testBefore();
		Constructor<WebSocketEventForwarder> constructor = WebSocketEventForwarder.class
		        .getDeclaredConstructor(String.class, FieldOfPlay.class, ForwardingDestination.class);
		constructor.setAccessible(true);
		this.forwarder = constructor.newInstance("A", this.fop, new ForwardingDestination(null, null));
	}

	@Test
	public void selectionIsForwardedWhenNoSessionIsLoaded() throws Exception {
		this.fop.setState(FOPState.INACTIVE);
		selectionIsForwarded();
	}

	@Test
	public void selectionIsForwardedDuringABreak() throws Exception {
		this.fop.fopEventPost(new FOPEvent.BreakStarted(BreakType.TECHNICAL, CountdownType.INDEFINITE, 0, null, true, this));
		assertEquals(FOPState.BREAK, this.fop.getState());
		selectionIsForwarded();
	}

	private void selectionIsForwarded() throws Exception {
		AgeGroup ageGroup = this.category.getAgeGroup();

		Map<String, Object> update = startMedals(ageGroup, this.category);
		assertEquals("ceremonyStarted", update.get("ceremonyEventType"));
		assertEquals("MEDALS", update.get("ceremonyType"));
		assertEquals("A", update.get("ceremonySession"));
		assertEquals(this.category.getDisplayName(), update.get("ceremonyCategory"));
		assertEquals(this.category.getCode(), update.get("ceremonyCategoryCode"));
		assertEquals(ageGroup.getKey(), update.get("ceremonyAgeGroupKey"));
		assertEquals(ageGroup.getChampionship().getName(), update.get("ceremonyChampionship"));

		update = startMedals(ageGroup, null);
		assertNull("the previous category is gone", update.get("ceremonyCategoryCode"));
		assertEquals(ageGroup.getName(), update.get("ceremonyAgeGroup"));
		assertEquals(ageGroup.getKey(), update.get("ceremonyAgeGroupKey"));

		this.fop.fopEventPost(new FOPEvent.CeremonyDone(CeremonyType.MEDALS, this));
		update = updateFor(new UIEvent.CeremonyDone(CeremonyType.MEDALS, this, this.fop), UIEvent.CeremonyDone.class);
		assertEquals("ceremonyDone", update.get("ceremonyEventType"));
		assertFalse(update.containsKey("ceremonySession"));
		assertFalse(update.containsKey("ceremonyAgeGroupKey"));
		assertFalse(update.containsKey("ceremonyChampionship"));

		// the end of the previous ceremony must not hide the next one
		assertEquals("ceremonyStarted", startMedals(ageGroup, null).get("ceremonyEventType"));
	}

	private Map<String, Object> startMedals(AgeGroup ageGroup, Category selected) throws Exception {
		this.fop.fopEventPost(new FOPEvent.CeremonyStarted(CeremonyType.MEDALS, this.session, ageGroup.getChampionship(),
		        ageGroup, selected, this));
		assertNotNull("the medals are being given", this.fop.getActiveCeremony());
		return updateFor(new UIEvent.CeremonyStarted(CeremonyType.MEDALS, this.session, selected, null, this, this.fop),
		        UIEvent.CeremonyStarted.class);
	}

	/** The update of a forwarder that has no destination, after the event. */
	@SuppressWarnings("unchecked")
	private <T extends UIEvent> Map<String, Object> updateFor(T e, Class<T> type) throws Exception {
		Method doCeremony = WebSocketEventForwarder.class.getDeclaredMethod("doCeremony", type);
		doCeremony.setAccessible(true);
		doCeremony.invoke(this.forwarder, e);
		Method createUpdate = WebSocketEventForwarder.class.getDeclaredMethod("createUpdate", UIEvent.class);
		createUpdate.setAccessible(true);
		return (Map<String, Object>) createUpdate.invoke(this.forwarder, e);
	}
}
