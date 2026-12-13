package app.owlcms.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athleteSort.AthleteSorter;
import app.owlcms.data.config.Config;
import app.owlcms.data.group.Group;
import app.owlcms.data.group.GroupRepository;
import app.owlcms.data.jpa.JPAService;

public class LotNumberAllocationTest {
    private Group groupA;
    private Group groupB;
    private List<Long> missingA;
    private List<Long> missingB;
    private final Map<Long, Integer> originalLots = new HashMap<>();
    private final Map<Long, Integer> originalStarts = new HashMap<>();
    private int maximum;

    @BeforeClass
    public static void setupTests() {
        TestStartup.init();
        JPAService.init(true, true);
        Config.initConfig();
        TestData.insertInitialData(5, true);
    }

    @AfterClass
    public static void tearDownTests() {
        JPAService.close();
    }

    @Before
    public void setupTest() {
        groupA = GroupRepository.findByName("A");
        groupB = GroupRepository.findByName("B");
        JPAService.runInTransaction(em -> {
            List<Athlete> athletes = AthleteRepository.doFindAll(em);
            int number = 100;
            for (Athlete athlete : athletes) {
                athlete.setLotNumber(++number);
                athlete.setStartNumber(number + 100);
            }
            maximum = number;
            List<Athlete> sessionA = athletes.stream().filter(a -> groupA.equals(a.getGroup())).toList();
            List<Athlete> sessionB = athletes.stream().filter(a -> groupB.equals(a.getGroup())).toList();
            sessionA.get(0).setLotNumber(null);
            sessionA.get(1).setLotNumber(0);
            sessionA.get(2).setLotNumber(-1);
            sessionB.get(0).setLotNumber(0);
            sessionB.get(1).setLotNumber(-1);
            missingA = sessionA.subList(0, 3).stream().map(Athlete::getId).toList();
            missingB = sessionB.subList(0, 2).stream().map(Athlete::getId).toList();
            for (Athlete athlete : athletes) {
                originalLots.put(athlete.getId(), athlete.getLotNumber());
                originalStarts.put(athlete.getId(), athlete.getStartNumber());
            }
            return null;
        });
    }

    @Test
    public void appendsOnlyMissingSessionLotsAndPreservesStartNumbers() {
        assertEquals(3, AthleteSorter.allocateMissingLotNumbers(groupA));
        assertEquals(0, AthleteSorter.allocateMissingLotNumbers(groupA));

        List<Athlete> stored = AthleteRepository.findAll();
        assertEquals(Set.of(maximum + 1, maximum + 2, maximum + 3), stored.stream()
                .filter(a -> missingA.contains(a.getId())).map(Athlete::getLotNumber).collect(Collectors.toSet()));
        for (Athlete athlete : stored) {
            if (!missingA.contains(athlete.getId())) {
                assertEquals(originalLots.get(athlete.getId()), athlete.getLotNumber());
            }
            assertEquals(originalStarts.get(athlete.getId()), athlete.getStartNumber());
        }
    }

    @Test
    public void concurrentSessionsAndRepeatedConfirmationUseDistinctSequentialLots() throws Exception {
        var executor = Executors.newFixedThreadPool(3);
        CountDownLatch ready = new CountDownLatch(3);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var results = List.of(groupA, groupB, groupA).stream().map(group -> executor.submit(() -> {
                ready.countDown();
                assertTrue(start.await(10, TimeUnit.SECONDS));
                return AthleteSorter.allocateMissingLotNumbers(group);
            })).toList();
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            int allocated = 0;
            for (var result : results) {
                allocated += result.get(20, TimeUnit.SECONDS);
            }
            assertEquals(5, allocated);
            List<Athlete> stored = AthleteRepository.findAll();
            assertEquals(IntStream.rangeClosed(maximum + 1, maximum + 5).boxed().collect(Collectors.toSet()),
                    stored.stream().filter(a -> missingA.contains(a.getId()) || missingB.contains(a.getId()))
                            .map(Athlete::getLotNumber).collect(Collectors.toSet()));
            for (Athlete athlete : stored) {
                if (!missingA.contains(athlete.getId()) && !missingB.contains(athlete.getId())) {
                    assertEquals(originalLots.get(athlete.getId()), athlete.getLotNumber());
                }
                assertEquals(originalStarts.get(athlete.getId()), athlete.getStartNumber());
            }
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test
    public void globalDrawStillNumbersAllAthletesAndClearsStartNumbers() {
        AthleteSorter.drawLots();
        List<Athlete> stored = AthleteRepository.findAll();
        assertEquals(IntStream.rangeClosed(1, stored.size()).boxed().collect(Collectors.toSet()),
                stored.stream().map(Athlete::getLotNumber).collect(Collectors.toSet()));
        assertTrue(stored.stream().allMatch(a -> a.getStartNumber() == 0));
    }

    @Test
    public void allocationStartsAtOneWhenNoPositiveLotExists() {
        JPAService.runInTransaction(em -> {
            AthleteRepository.doFindAll(em).forEach(a -> a.setLotNumber(null));
            return null;
        });
        assertEquals(false, AthleteRepository.anyLotNumberDrawn());
        JPAService.runInTransaction(em -> {
            List<Athlete> athletes = AthleteRepository.doFindAll(em);
            athletes.get(0).setLotNumber(0);
            return null;
        });
        assertEquals(false, AthleteRepository.anyLotNumberDrawn());
        int sessionSize = AthleteRepository.findAllByGroupAndWeighIn(groupA, (Boolean) null).size();
        assertEquals(sessionSize, AthleteSorter.allocateMissingLotNumbers(groupA));
        List<Athlete> stored = AthleteRepository.findAll();
        assertEquals(IntStream.rangeClosed(1, sessionSize).boxed().collect(Collectors.toSet()),
                stored.stream().filter(a -> groupA.equals(a.getGroup()))
                        .map(Athlete::getLotNumber).collect(Collectors.toSet()));
        assertTrue(stored.stream().filter(a -> !groupA.equals(a.getGroup())).allMatch(a -> a.getLotNumber() == 0));
    }
}
