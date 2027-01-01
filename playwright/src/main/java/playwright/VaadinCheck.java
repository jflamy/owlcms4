package playwright;

import static playwright.JuryScenario.ATTEMPT_LINE;
import static playwright.JuryScenario.buttonVisible;
import static playwright.JuryScenario.clockTimers;
import static playwright.JuryScenario.dialogContains;
import static playwright.JuryScenario.esc;
import static playwright.JuryScenario.js;
import static playwright.JuryScenario.pause;
import static playwright.JuryScenario.pauseUntil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Download;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.BoundingBox;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.ScreenshotAnimations;

import playwright.JuryScenario.Check;
import playwright.JuryScenario.Timing;

/**
 * Realistic check of owlcms through the browser, to run after each update of Vaadin
 * ({@code scripts/run-vaadin-check.sh}). A session of one athlete is run from the weigh-in to the medals: settings,
 * weigh-in form, document downloads, Announcer, Jury Control, attempt board and scoreboards, export of the session
 * results, medal ceremony. The clock, the three referees and the four jurors are simulated with MQTT.
 *
 * <p>
 * The weigh-in form is downloaded before the weigh-in, the empty protocol after it. Before the lifting, the Announcer goes
 * through the countdown, the introduction of the athletes and the introduction of the officials.
 *
 * <p>
 * The first snatch is a normal lift with the clock reported stage by stage. The Marshal changes the weight of the second
 * snatch on the athlete card. The break before clean and jerk is ended from the break dialog. The seven-person
 * Adjudication Panel (jury of four, Video Playback Technology) reverses the first clean and jerk, which is reported stage
 * by stage. On the other lifts the jury agrees with the referees; two of them are missed.
 *
 * <p>
 * After the session the Announcer starts the medal ceremony, which has its own tab, then moves on to the next session and
 * starts a short countdown to the snatch, which runs out. The public scoreboard shows the medals until the ceremony is
 * ended, the warm-up scoreboard shows the next session.
 *
 * <p>
 * The report {@code <out>/index.html} has the screenshots of every stage. Errors in the browser consoles, failed
 * requests and ERROR lines in the server log also make the check fail.
 */
public class VaadinCheck {

	private static final String BODY_WEIGHT = "68.30";
	private static final int SNATCH = 72;
	/** the second snatch, after the change by the Marshal; it is the best one */
	private static final int CHANGED_SNATCH = 74;
	private static final int CLEAN_JERK = 88;
	/** the clean and jerk is good on the second attempt, at the weight of the first */
	private static final int TOTAL = CHANGED_SNATCH + CLEAN_JERK;
	private static final String CATEGORY_LIMIT = "70";
	/** an athlete of another session, who must not be on the documents of the session */
	private static final String OTHER_SESSION_ATHLETE = "Edwards";
	/** the session that follows, and one of its athletes */
	private static final String NEXT_SESSION = "F1";
	private static final String NEXT_SESSION_ATHLETE = "Perez";
	private static final String NEXT_SESSION_FIRST_ATHLETE = "Williams";
	/** the medalists of the category for the total: the other two are in the previous session */
	private static final List<String> OTHER_MEDALISTS = List.of("Hernandez", "Hall");
	/** with Video Playback Technology, a jury of four and the referees are the seven-person Adjudication Panel */
	private static final int JURORS = 4;
	private static final String[] GOOD = { "good", "good", "good" };
	private static final String[] BAD = { "bad", "bad", "bad" };
	private static final String[] GOOD_2_TO_1 = { "good", "bad", "good" };
	private static final String[] BAD_2_TO_1 = { "bad", "good", "bad" };
	private static final String[] JURY_GOOD = { "good", "good", "good", "good" };
	private static final String[] JURY_BAD = { "bad", "bad", "bad", "bad" };
	private static final String NO_JURY_VOTE = "empty,empty,empty,empty";

	private static final String OFFICE = "office";
	private static final String SPEAKER = "speaker";
	private static final String MARSHAL = "marshal";
	private static final String JURY = "jury";
	private static final String ATTEMPT = "attempt";
	private static final String SCOREBOARD = "scoreboard";
	private static final String PUBLIC = "public";
	private static final String CEREMONY = "ceremony";
	/** the pages of the platform, in the order of the report */
	private static final List<String> PLATFORM = List.of(ATTEMPT, SCOREBOARD, SPEAKER, JURY, PUBLIC);

	/** the pages shown during the medals */
	private static final List<String> MEDALS = List.of(PUBLIC, SCOREBOARD, ATTEMPT, CEREMONY);

	private static final Map<String, String> PAGE_TITLES = Map.of(OFFICE, "Office", SPEAKER, "Announcer",
	        MARSHAL, "Marshal", JURY,
	        "Jury Control", ATTEMPT, "Attempt board", SCOREBOARD, "Scoreboard (warm-up)", PUBLIC, "Public scoreboard",
	        CEREMONY, "Medal Ceremony");

	/** a log line at level ERROR: time, level */
	private static final Pattern SERVER_ERROR = Pattern.compile("^\\S+\\s+ERROR\\s");

	record Row(int number, String title, String expected, List<String> actions, List<String> checks,
	        Map<String, String> shots) {
	}

	private final Map<String, String> options;
	private final String base;
	private final String session;
	private final String athlete;
	private final Path out;
	private final Timing timing;
	private final Map<String, Page> pages = new LinkedHashMap<>();
	private final List<Row> rows = new ArrayList<>();
	private List<String> actions = new ArrayList<>();
	private final List<String> browserErrors = Collections.synchronizedList(new ArrayList<>());
	private MqttClient mqtt;
	private int failures;
	/** true while the pages are being closed or changed on purpose: aborted requests are normal */
	private volatile boolean closing;

	VaadinCheck(Map<String, String> options) throws IOException {
		this.options = options;
		this.base = options.get("base");
		this.session = options.get("session");
		this.athlete = options.get("athlete");
		this.out = Path.of(options.get("out"));
		this.timing = Timing.load(Path.of(options.get("timing")));
	}

	public static void main(String[] args) throws Exception {
		Map<String, String> options = new LinkedHashMap<>();
		for (String arg : args) {
			int eq = arg.indexOf('=');
			options.put(arg.substring(2, eq > 0 ? eq : arg.length()), eq > 0 ? arg.substring(eq + 1) : "true");
		}
		for (String required : List.of("base", "mqtt", "session", "athlete", "out", "timing", "server-log")) {
			if (options.getOrDefault(required, "").isBlank()) {
				throw new IllegalArgumentException("--" + required + " is required; use scripts/run-vaadin-check.sh");
			}
		}
		System.exit(new VaadinCheck(options).run() == 0 ? 0 : 1);
	}

	int run() throws Exception {
		JuryScenario.deleteRecursively(this.out);
		Files.createDirectories(this.out);
		this.mqtt = new MqttClient(this.options.get("mqtt"), "owlcms-vaadin-check-" + System.currentTimeMillis(),
		        new MemoryPersistence());
		this.mqtt.connect();
		BrowserType.LaunchOptions launch = new BrowserType.LaunchOptions()
		        .setHeadless(!this.options.containsKey("headed")).setChannel(UpdateCheck.browserChannel());
		try (Playwright playwright = Playwright.create(); Browser browser = playwright.chromium().launch(launch)) {
			try {
				scenario(browser);
			} catch (Exception e) {
				aborted(e);
			} finally {
				this.closing = true;
				errorsRow();
				writeReport();
			}
		} finally {
			this.mqtt.disconnect();
			this.mqtt.close();
		}
		System.out.println("report: " + this.out.resolve("index.html").toAbsolutePath());
		System.out.println(this.failures == 0 ? "all checks passed" : this.failures + " check(s) failed");
		return this.failures;
	}

	// ------------------------------------------------------------------ the session

	private void scenario(Browser browser) throws Exception {
		open(browser, OFFICE, "", 1920, 1080);
		settings();
		weighInForm();
		weighIn();
		emptyProtocol();

		String fop = "?fop=A";
		open(browser, SPEAKER, "lifting/announcer" + fop + "&group=" + this.session, 1920, 1080);
		open(browser, MARSHAL, "lifting/marshall" + fop, 1920, 1080);
		open(browser, JURY, "jurykeypad" + fop, 1280, 800);
		open(browser, ATTEMPT, "displays/attemptBoard" + fop, 1920, 1080);
		open(browser, SCOREBOARD, "displays/resultsLeaders" + fop + "&decisionSection=true", 1920, 1080);
		open(browser, PUBLIC, "displays/publicScoreboard" + fop, 1920, 1080);
		platformReady();
		beforeLifting();

		firstLift();
		weightChange();
		lift("Snatch 2", 2, CHANGED_SNATCH, GOOD);
		long lastVote = lift("Snatch 3", 3, CHANGED_SNATCH + 1, BAD_2_TO_1);
		cleanAndJerkBreak(lastVote);
		reversedLift();
		lift("Clean and jerk 2", 5, CLEAN_JERK, GOOD_2_TO_1);
		lastVote = lift("Clean and jerk 3", 6, CLEAN_JERK + 1, BAD);
		endOfSession(lastVote);
		sessionResults();
		medalCeremony();
		nextSession();
		endOfMedals();
	}

	/** the settings that the jury decisions depend on; Vaadin check boxes, tabs and forms */
	private void settings() throws IOException {
		Page page = page(OFFICE);
		String configPage = this.base + "/preparation/config";
		Map<String, Boolean> features = new LinkedHashMap<>();
		features.put("automaticBreakNoVPT", false);
		features.put("juryDecisionsOnScoreboard", true);
		JuryScenario.openFeaturesTab(page, configPage);
		features.forEach((id, on) -> JuryScenario.setChecked(JuryScenario.switchBox(page, id), on));
		JuryScenario.clickUpdate(page);
		JuryScenario.openFeaturesTab(page, configPage);
		action("Features: automaticBreakNoVPT off, juryDecisionsOnScoreboard on, Update, then the page is reopened");
		List<Check> checks = new ArrayList<>();
		features.forEach((id, on) -> checks.add(fact(OFFICE, id + " is " + (on ? "on" : "off"),
		        JuryScenario.isChecked(JuryScenario.switchBox(page, id)) == on)));
		step("System settings", "The two features keep the values given.", List.of(OFFICE), checks);

		String competitionPage = this.base + "/preparation/competition/1";
		navigate(page, competitionPage);
		JuryScenario.setChecked(JuryScenario.vptBox(page), true);
		JuryScenario.clickUpdate(page);
		navigate(page, competitionPage);
		action("Competition Rules: Video Playback Technology in use, Update, then the page is reopened");
		Locator jurySize = page.locator("vaadin-form-item").filter(new Locator.FilterOptions().setHasText("Jury Size"))
		        .locator("vaadin-combo-box").first();
		step("Competition settings", "The jury has " + JURORS + " members, Video Playback Technology is in use.", List.of(OFFICE),
		        List.of(fact(OFFICE, "Video Playback Technology is on",
		                JuryScenario.isChecked(JuryScenario.vptBox(page))),
		                fact(OFFICE, "the jury size is " + JURORS, String.valueOf(JURORS)
		                        .equals(jurySize.locator("input").inputValue()))));
	}

	private void weighIn() throws IOException {
		Page page = page(OFFICE);
		navigate(page, this.base + "/preparation/weighin?group=" + this.session);
		Locator name = page.locator("vaadin-grid-cell-content:visible").filter(new Locator.FilterOptions()
		        .setHasText(Pattern.compile("^\\s*" + this.athlete.replaceAll("\\W", ".") + "\\s*$", Pattern.CASE_INSENSITIVE)))
		        .first();
		name.waitFor();
		step("Weigh-in page of session " + this.session, this.athlete + " is the only athlete of the session.",
		        List.of(OFFICE), List.of(gridShows(this.athlete)));

		name.click();
		action("Click on the athlete");
		formField(page, "Body Weight").waitFor();
		fill(page, "Body Weight", BODY_WEIGHT);
		fill(page, "Snatch Decl.", String.valueOf(SNATCH));
		fill(page, "C&J Decl.", String.valueOf(CLEAN_JERK));
		step("Weigh-in form", "Body weight " + BODY_WEIGHT + ", declarations " + SNATCH + " and " + CLEAN_JERK
		        + " are typed; no field is in error.", List.of(OFFICE),
		        List.of(new Check(OFFICE, "no field is in error", """
		                ![...document.querySelectorAll('vaadin-text-field, vaadin-combo-box')]
		                  .some(f => f.offsetWidth && f.hasAttribute('invalid'))
		                """)));

		page.locator("vaadin-button:text-is('Update'):visible").last().click();
		action("Click Update");
		page.waitForTimeout(1500);
		step("Weigh-in saved", "The form is closed and the grid shows the new values.", List.of(OFFICE),
		        List.of(gridShows(BODY_WEIGHT), gridShows(String.valueOf(SNATCH)),
		                gridShows(String.valueOf(CLEAN_JERK))));
	}

	/** from the documents page, before the weigh-in */
	private void weighInForm() throws IOException {
		Page page = page(OFFICE);
		navigate(page, this.base + "/preparation/documents");
		onLineOf(page.locator("vaadin-grid-cell-content:text-is('" + this.session + "'):visible").first(),
		        page.locator("vaadin-grid vaadin-checkbox:visible")).click();
		action("Documents: select session " + this.session);
		Path form = download(page, "Weigh-In Form", "WeighInForm", "weigh-in-form.xlsx");
		TreeSet<String> values = workbookValues(form);
		step("Weigh-In Form downloaded before the weigh-in", "The form has the athlete of the session and nobody else.",
		        List.of(OFFICE), List.of(contains(form, values, this.athlete), contains(form, values, this.session),
		                fact(OFFICE, form.getFileName() + " does not have " + OTHER_SESSION_ATHLETE + ", of another session",
		                        !has(values, OTHER_SESSION_ATHLETE))));
	}

	private void emptyProtocol() throws IOException {
		Page page = page(OFFICE);
		Path protocol = download(page, "Empty Protocol", "EmptyWithDeclaration", "empty-protocol.xlsx");
		TreeSet<String> values = workbookValues(protocol);
		step("Empty Protocol downloaded from the weigh-in page", "The workbook has the athlete with the new values.",
		        List.of(OFFICE), List.of(contains(protocol, values, this.athlete),
		                contains(protocol, values, BODY_WEIGHT), contains(protocol, values, String.valueOf(SNATCH)),
		                contains(protocol, values, String.valueOf(CLEAN_JERK))));
	}

	private void platformReady() throws Exception {
		Page jury = page(JURY);
		// Jury Control offers the sizes up to the one of the competition; the platform keeps its own
		jury.locator("vaadin-select").first().click();
		jury.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName(String.valueOf(JURORS)).setExact(true))
		        .first().click();
		action("Jury Control: " + JURORS + " jurors selected");
		jury.waitForTimeout(1500);
		String jurors = JuryScenario.jurySizeShown(jury);
		step("The session is loaded", "The Announcer has loaded session " + this.session
		        + "; lifting has not started. Jury Control has " + JURORS + " jurors.",
		        PLATFORM, List.of(new Check(SPEAKER, "Start Lifting is offered", buttonVisible("Start Lifting")),
		                fact(JURY, JURORS + " jurors", String.valueOf(JURORS).equals(jurors))));
		if (!String.valueOf(JURORS).equals(jurors)) {
			throw new IllegalStateException("the jury size is " + jurors + ": the decisions cannot be checked");
		}
	}

	/** the countdown to the introduction, then the introduction of the athletes and of the officials */
	private void beforeLifting() throws Exception {
		List<String> shown = List.of(ATTEMPT, SCOREBOARD, SPEAKER, PUBLIC);
		clickButton(SPEAKER, "Countdown");
		startTimer("0:05");
		page(SPEAKER).waitForTimeout(500);
		step("Countdown to the introduction", "The countdown of five seconds is running on the boards.", shown,
		        plus(countsDown(2, ATTEMPT, SCOREBOARD), attemptShows("Time before Introduction")));

		page(ATTEMPT).waitForTimeout(3000);
		step("Introduction of the athletes", "The countdown has run out: the introduction has started by itself and goes on.",
		        shown, lasts(attemptMessage("Introduction of Athletes"), 4));

		// the break dialog closes when the countdown runs out
		clickButton(SPEAKER, "Introduction");
		clickButton(SPEAKER, "End Introduction");
		page(SPEAKER).waitForTimeout(1000);
		clickButton(SPEAKER, "Start Officials");
		page(SPEAKER).waitForTimeout(1000);
		step("Introduction of the officials", "The countdown to the snatch has started by itself; it is running while the "
		        + "boards show the introduction.", shown,
		        plus(countsDown(4, ATTEMPT, SCOREBOARD), attemptMessage("Introduction of Officials")));
		clickButton(SPEAKER, "End Officials");
		page(SPEAKER).waitForTimeout(1000);
		clickButton(SPEAKER, "End Break");
	}

	/** starts the countdown, or sets it again, in the break dialog of the Announcer */
	private void startTimer(String minutesAndSeconds) {
		Page speaker = page(SPEAKER);
		Locator duration = speaker.locator("vaadin-dialog input:visible").last();
		duration.click();
		duration.selectText();
		duration.pressSequentially(minutesAndSeconds);
		duration.press("Tab");
		speaker.waitForTimeout(500);
		action("Break dialog: duration " + minutesAndSeconds);
		clickButton(SPEAKER, "Start Timer");
	}

	/** the clock before, during and after a first attempt, stage by stage */
	private void clockStages(String title, int weight) throws Exception {
		step(title + "athlete called, clock at 1:00", "The athlete is called with " + weight
		        + " kg; the clock shows 1:00 and is not running.",
		        PLATFORM, plus(onAttempt(1, weight), clock(SPEAKER, false, "1:00"), clock(ATTEMPT, false, "1:00"),
		                clock(SCOREBOARD, false, "1:00")));

		publish("owlcms/clock/A", "start");
		pause(5000);
		step(title + "clock running", "The clock has been running for five seconds on every screen.", PLATFORM,
		        List.of(clock(SPEAKER, true, null), clock(ATTEMPT, true, null), clock(SCOREBOARD, true, null)));

		publish("owlcms/clock/A", "stop");
		pause(1000);
		step(title + "clock stopped", "The clock is stopped at the same time on every screen; no decision yet.",
		        PLATFORM, List.of(clock(SPEAKER, false, null), clock(ATTEMPT, false, null),
		                clock(SCOREBOARD, false, null), fact(ATTEMPT, "same time on the three screens ("
		                        + clockText(ATTEMPT) + ")", clockText(ATTEMPT).equals(clockText(SPEAKER))
		                                && clockText(ATTEMPT).equals(clockText(SCOREBOARD)))));
	}

	/** Snatch 1: a normal lift, with the stages of the clock */
	private void firstLift() throws Exception {
		clockStages("Snatch 1: ", SNATCH);
		decisions("Snatch 1", 1, SNATCH, GOOD, new ArrayList<>());
	}

	/** Clean and jerk 1, stage by stage: good lift for the referees, no lift for the Adjudication Panel */
	private void reversedLift() throws Exception {
		String title = "Clean and jerk 1: ";
		clockStages(title, CLEAN_JERK);

		referees(GOOD);
		pause(1000);
		step(title + "decisions of the referees", "Good Lift: three white lights; the four jury circles are empty.",
		        PLATFORM, List.of(votes(GOOD, NO_JURY_VOTE), block(GOOD, NO_JURY_VOTE)));

		jurors(JURY_BAD);
		pause(1000);
		step(title + "decisions of the jury", "Four red circles next to the three white lights: the majority of the "
		        + "seven is against the Good Lift. The competition stops by itself for an Adjudication Panel Review.",
		        PLATFORM, List.of(votes(GOOD, "red,red,red,red"), block(GOOD, "red,red,red,red"),
		                new Check(SPEAKER, "the Announcer waits for the decision", dialogContains("Waiting for")),
		                new Check(JURY, "Call for Votes is offered", buttonVisible("Call for Votes"))));

		clickButton(JURY, "Call for Votes");
		pause(1500);
		step(title + "new vote called", "The seven votes are cleared on the boards.", PLATFORM,
		        List.of(JuryScenario.attemptVotesCheck("the seven votes are cleared", "none,none,none", NO_JURY_VOTE)));

		String[] newReferees = { "good", "bad", "bad" };
		String[] newJury = { "good", "bad", "bad", "bad" };
		referees(newReferees);
		jurors(newJury);
		pause(1500);
		step(title + "new vote of the panel", "Two white, five red: No Lift. The boards show the seven votes; Jury "
		        + "Control asks for the rule.", PLATFORM,
		        List.of(votes(newReferees, "white,red,red,red"), block(newReferees, "white,red,red,red"),
		                new Check(JURY, "the rule dialog is open", dialogContains("Bending"))));

		page(JURY).locator("vaadin-button[aria-label^='1 - ']:visible").first().click();
		long outcome = System.nanoTime();
		action("The Jury Chair picks rule 1 on Jury Control");
		pause(1500);
		step(title + "outcome of the lift", "No Lift, with the rule, on the boards and in the Announcer dialog.",
		        PLATFORM, List.of(JuryScenario.outcomeCardCheck(false, true), decisionBlockOutcome(),
		                new Check(SPEAKER, "the Announcer sees NO LIFT", dialogContains("NO LIFT")),
		                cell(SCOREBOARD, 4, "fail", CLEAN_JERK), cell(PUBLIC, 4, "fail", CLEAN_JERK)));

		clickButton(SPEAKER, "Close");
		pauseUntil(outcome, this.timing.outcomeCard() + 2000);
		pause(this.timing.decisionVisible());
		step(title + "lifting resumes", "The No Lift is recorded. The athlete is called again with " + CLEAN_JERK
		        + " kg; he follows himself, the clock is at 2:00.", PLATFORM,
		        plus(onAttempt(2, CLEAN_JERK), JuryScenario.outcomeCardGoneCheck(), clock(ATTEMPT, false, "2:00"),
		                clock(SPEAKER, false, "2:00")));
	}

	/** the Marshal enters a declaration and a change for the second snatch, before the clock is started */
	private void weightChange() throws IOException {
		Page marshal = page(MARSHAL);
		marshal.locator("vaadin-grid-cell-content:visible").filter(new Locator.FilterOptions()
		        .setHasText(Pattern.compile("^\\s*" + this.athlete.replaceAll("\\W", ".") + "\\s*$", Pattern.CASE_INSENSITIVE)))
		        .first().click();
		action("Marshal: click on the athlete");
		cardField(marshal, "2_2", "Snatch 2, declaration", SNATCH + 1);
		cardField(marshal, "3_2", "Snatch 2, change 1", CHANGED_SNATCH);
		step("Snatch 2: weight change on the athlete card", "The automatic progression of " + (SNATCH + 1) + " kg is declared and the change to "
		        + CHANGED_SNATCH + " kg is typed; no field is in error.", List.of(MARSHAL),
		        List.of(new Check(MARSHAL, "no field is in error", """
		                ![...document.querySelectorAll('vaadin-text-field')]
		                  .some(f => f.offsetWidth && f.hasAttribute('invalid'))
		                """)));

		marshal.locator("vaadin-button:text-is('Update'):visible").last().click();
		action("Click Update");
		step("Snatch 2: weight changed", "The athlete is still called for the second snatch, now with " + CHANGED_SNATCH
		        + " kg, on every screen; the clock is still at 2:00.", List.of(ATTEMPT, SCOREBOARD, MARSHAL, SPEAKER, PUBLIC),
		        plus(onAttempt(2, CHANGED_SNATCH), clock(SPEAKER, false, "2:00"), clock(ATTEMPT, false, "2:00"),
		                requested(SCOREBOARD, 2, CHANGED_SNATCH), requested(PUBLIC, 2, CHANGED_SNATCH),
		                new Check(MARSHAL, "the card is closed", "![...document.querySelectorAll('vaadin-button')]"
		                        + ".some(b => b.offsetWidth && b.innerText.trim() === 'Update')")));
	}

	/** a field of the athlete card; its id is the line and the column in the card */
	private void cardField(Page page, String id, String name, int weight) {
		Locator input = page.locator("vaadin-text-field[id='" + id + "']:visible input");
		input.click();
		input.selectText();
		input.pressSequentially(String.valueOf(weight));
		input.press("Tab");
		page.waitForTimeout(500);
		action("Athlete card, " + name + ": " + weight);
	}

	/**
	 * One lift on which the jury agrees with the referees, reported in one row.
	 *
	 * @param n        the lift, 1 to 6
	 * @param decision the decisions of the three referees; the four jurors vote like the majority
	 * @return the time of the last jury vote
	 */
	private long lift(String title, int n, int weight, String[] decision) throws Exception {
		List<Check> checks = new ArrayList<>();
		// before the lift: read now, reported with the decisions
		for (Check check : onAttempt((n - 1) % 3 + 1, weight)) {
			checks.add(fact(check.page(), check.description() + ", before the lift", holds(check)));
		}
		publish("owlcms/clock/A", "start");
		pause(2000);
		for (Check check : List.of(clock(SPEAKER, true, null), clock(ATTEMPT, true, null),
		        clock(SCOREBOARD, true, null))) {
			checks.add(fact(check.page(), check.description() + ", during the lift", holds(check)));
		}
		publish("owlcms/clock/A", "stop");
		pause(500);
		return decisions(title, n, weight, decision, checks);
	}

	/** the decisions of a lift on which the jury agrees with the referees; reported after the checks already made */
	private long decisions(String title, int n, int weight, String[] decision, List<Check> checks) throws Exception {
		long white = Arrays.stream(decision).filter("good"::equals).count();
		boolean good = white >= 2;
		referees(decision);
		pause(1000);
		jurors(good ? JURY_GOOD : JURY_BAD);
		long lastVote = System.nanoTime();
		pause(1000);
		String colors = JuryScenario.colors(good ? JURY_GOOD : JURY_BAD);
		checks.add(votes(decision, colors));
		checks.add(block(decision, colors));
		checks.add(cell(SCOREBOARD, n, good ? "good" : "fail", weight));
		checks.add(cell(PUBLIC, n, good ? "good" : "fail", weight));
		if (n < 6) {
			// the last snatch ends the snatch
			int done = n % 3;
			checks.add(sessionLine("Session " + this.session + (n < 3 ? " Snatch" : " Clean&Jerk") + " \u2013 "
			        + (done == 0 ? "No attempts done." : done == 1 ? "1 attempt done." : done + " attempts done.")));
		}
		step(title + ": " + weight + " kg, " + (good ? "Good Lift" : "No Lift"),
		        "The referees give " + white + " white and " + (decision.length - white) + " red; the four jurors agree with "
		                + "the majority: four " + (good ? "white" : "red")
		                + " circles. The scoreboards show the result.",
		        PLATFORM, checks);
		// the attempt board keeps the decisions for this time after the last jury vote
		pauseUntil(lastVote, this.timing.juryDecisionHold() + 1500);
		return lastVote;
	}

	private void cleanAndJerkBreak(long lastVote) throws Exception {
		pauseUntil(lastVote, this.timing.juryDecisionHold() + 2500);
		step("Break before clean and jerk", "The break has started by itself; it counts down on the attempt board "
		        + "and the warm-up scoreboard. The public scoreboard has no clock at the top; its bottom block still shows "
		        + "the last decision.", PLATFORM,
		        List.of(breakTimer(ATTEMPT, true), breakTimer(SCOREBOARD, true)));

		clickButton(SPEAKER, "Time before Clean");
		page(SPEAKER).waitForTimeout(1000);
		step("The Announcer opens the break dialog", "The dialog shows the break under way and offers End Break.",
		        List.of(SPEAKER), List.of(new Check(SPEAKER, "the dialog is open",
		                dialogContains("Before Clean & Jerk") + " && " + dialogContains("End Break"))));

		page(SPEAKER).locator("vaadin-button:text-is('End Break'):visible").first().click();
		action("The Announcer clicks End Break in the dialog");
		pause(2000);
		step("The break is ended", "The dialog is closed; the athlete is called for the first clean and jerk with "
		        + CLEAN_JERK + " kg.", PLATFORM,
		        plus(onAttempt(1, CLEAN_JERK), breakTimer(ATTEMPT, false), breakTimer(SCOREBOARD, false),
		                clock(ATTEMPT, false, null),
		                new Check(SPEAKER, "the dialog is closed", "!(" + dialogContains("End Break") + ")")));
	}

	private void endOfSession(long lastVote) throws IOException {
		pauseUntil(lastVote, this.timing.juryDecisionHold() + 2500);
		step("End of the session", "The boards show the end of the session; the total is " + TOTAL + ".", PLATFORM,
		        List.of(total(SCOREBOARD, TOTAL), total(PUBLIC, TOTAL),
		                new Check(ATTEMPT, "no longer on a lift", """
		                        !document.querySelector('attempt-board-template')?.shadowRoot
		                          ?.querySelector('#athleteTimer')?.checkVisibility()
		                        """)));
	}

	private void sessionResults() throws IOException {
		Page page = page(OFFICE);
		navigate(page, this.base + "/results/results?group=" + this.session);
		step("Session results", "The results page has the total " + TOTAL + ".", List.of(OFFICE),
		        List.of(gridShows(this.athlete), gridShows(String.valueOf(TOTAL))));

		Path results = download(page, "Registration Category Results", "Protocol", "session-results.xlsx");
		TreeSet<String> values = workbookValues(results);
		step("Session results exported", "The workbook has the athlete, the best lifts and the total.", List.of(OFFICE),
		        List.of(contains(results, values, this.athlete),
		                contains(results, values, String.valueOf(CHANGED_SNATCH)),
		                contains(results, values, String.valueOf(CLEAN_JERK)),
		                contains(results, values, String.valueOf(TOTAL))));
	}

	/** the Announcer opens the ceremony in its own tab and starts it; the medals are on the public scoreboard */
	private void medalCeremony() throws Exception {
		Page ceremony = openCeremony();
		// the age group is closed when all its medals fit on the board
		ceremony.locator("vaadin-grid-tree-toggle:not([expanded]):not([leaf]):visible").last().click();
		action("Medal Ceremony: open the age group");
		step("Medal Ceremony tab", "The Announcer has opened the tab on session " + this.session
		        + "; its category is listed. The ceremony has not started.", MEDALS,
		        List.of(gridShows(CEREMONY, CATEGORY_LIMIT),
		                ceremonySession(this.session), endCeremony(false)));

		startCeremony(ceremony);
		List<Check> checks = new ArrayList<>(lasts(attemptMessage("Medal Ceremony"), 4));
		checks.add(endCeremony(true));
		checks.addAll(medals());
		step("Medal ceremony of the category", "The public scoreboard shows the medalists of the category; "
		        + this.athlete + " has the gold medal for the total. The attempt board shows Medal Ceremony.", MEDALS,
		        checks);
	}

	/** during the medals, the Announcer selects the next session, then starts its countdown */
	private void nextSession() throws Exception {
		Page speaker = page(SPEAKER);
		speaker.locator("vaadin-menu-bar-button").filter(new Locator.FilterOptions().setHasText(this.session)).first()
		        .click();
		speaker.getByRole(AriaRole.MENUITEM, new Page.GetByRoleOptions().setName(NEXT_SESSION).setExact(true)).last()
		        .click();
		action("Announcer: select session " + NEXT_SESSION + " in the Session menu");
		speaker.waitForTimeout(1500);
		List<String> shown = List.of(PUBLIC, SCOREBOARD, ATTEMPT, CEREMONY, SPEAKER);
		step("Next session selected during the medals", "The medals go on: the public scoreboard and the attempt board do "
		        + "not change. The warm-up scoreboard waits for the next session, which has not started.", shown,
		        plus(medals(), attemptMessage("Medal Ceremony"), endCeremony(true),
		                new Check(SCOREBOARD, "the board waits for the next session",
		                        "document.querySelector('results-template')?.shadowRoot?.textContent"
		                                + ".includes('Waiting for next session')")));

		clickButton(SPEAKER, "Countdown");
		speaker.locator("vaadin-dialog vaadin-radio-button:visible")
		        .filter(new Locator.FilterOptions().setHasText("Before Snatch")).first().click();
		action("Break dialog: Before Snatch");
		startTimer("0:05");
		speaker.waitForTimeout(500);
		List<Check> checks = new ArrayList<>(countsDown(2, ATTEMPT, SCOREBOARD));
		checks.addAll(medals());
		checks.addAll(List.of(attemptMessage("Medal Ceremony"), endCeremony(true), nextSessionShown(SCOREBOARD)));
		step("Countdown to the snatch during the medals", "The public scoreboard still shows the medals. The countdown of "
		        + "five seconds is running under Medal Ceremony on the attempt board, and at the bottom of the warm-up "
		        + "scoreboard, which shows session " + NEXT_SESSION + ".", shown, checks);

		speaker.waitForTimeout(4000);
		checks = new ArrayList<>(medals());
		// deliberate: the coaches and the officials need to know who is coming
		checks.addAll(List.of(noBreakTimer(ATTEMPT), firstAthleteCalled(), clock(ATTEMPT, false, "1:00"),
		        noBreakTimer(SCOREBOARD), endCeremony(true), nextSessionShown(SCOREBOARD)));
		step("The countdown has run out during the medals", "The countdown is no longer shown. The medals go on until "
		        + "they are ended: the public scoreboard still shows them. The attempt board already shows the first athlete, "
		        + "because the coaches and the officials need to know who is coming.", shown, checks);
	}

	private void endOfMedals() throws Exception {
		clickButton(CEREMONY, "End Medal Ceremony");
		page(CEREMONY).waitForTimeout(1000);
		step("End of the medal ceremony", "Every board shows session " + NEXT_SESSION + ", ready for the first snatch.",
		        List.of(PUBLIC, SCOREBOARD, ATTEMPT, CEREMONY, SPEAKER),
		        List.of(endCeremony(false), medalsHidden(), nextSessionShown(PUBLIC), nextSessionShown(SCOREBOARD),
		                firstAthleteCalled(),
		                new Check(SCOREBOARD, "neither the medals nor the countdown are shown", """
		                        !/Medal Ceremony|Time before/.test([...(document.querySelector('results-template')
		                          ?.shadowRoot?.querySelectorAll('*') || [])].filter(e => !e.children.length
		                          && e.checkVisibility()).map(e => e.textContent).join(' '))
		                        """),
		                clock(SCOREBOARD, false, "1:00"),
		                clock(ATTEMPT, false, "1:00"), clock(SPEAKER, false, "1:00")));
	}

	private static Check firstAthleteCalled() {
		return attemptText("the board shows " + NEXT_SESSION_FIRST_ATHLETE + ", the first athlete of session "
		        + NEXT_SESSION, "lines[0]?.toUpperCase() === " + js(NEXT_SESSION_FIRST_ATHLETE.toUpperCase()));
	}

	/** the medalists of the category on the public scoreboard */
	private List<Check> medals() {
		List<Check> checks = new ArrayList<>();
		checks.add(medalRow(this.athlete, 1, TOTAL));
		for (String medalist : OTHER_MEDALISTS) {
			checks.add(medalRow(medalist, OTHER_MEDALISTS.indexOf(medalist) + 2, null));
		}
		return checks;
	}

	/** the only text at the top of the attempt board */
	private static Check attemptMessage(String text) {
		return attemptText("the board shows only " + text, "lines.join('|') === " + js(text));
	}

	/** one of the lines at the top of the attempt board; the other is the session */
	private static Check attemptShows(String text) {
		return attemptText("the board shows " + text, "lines.includes(" + js(text) + ")");
	}

	private static Check attemptText(String description, String condition) {
		return new Check(ATTEMPT, description, """
		        (() => {
		          const names = [...(document.querySelector('attempt-board-template')?.shadowRoot
		            ?.querySelectorAll('[data-testid$="-last-name"], [data-testid$="-first-name"]') || [])];
		          const lines = names.filter(n => n.checkVisibility()).map(n => n.innerText.trim()).filter(Boolean);
		          return %s;
		        })()
		        """.formatted(condition));
	}

	/** the window that the button of the Announcer, or of its break dialog, opens */
	private Page openCeremony() {
		Page ceremony = page(SPEAKER).waitForPopup(() -> clickButton(SPEAKER, "Medal Ceremony"));
		watch(CEREMONY, ceremony);
		ceremony.waitForLoadState(LoadState.NETWORKIDLE);
		return ceremony;
	}

	private static Check ceremonySession(String session) {
		return new Check(CEREMONY, "session " + session + " is selected", """
		        [...document.querySelectorAll('vaadin-menu-bar-button')]
		          .some(b => b.offsetWidth && b.innerText.trim().startsWith(%s))
		        """.formatted(js(session)));
	}

	private static Check medalsHidden() {
		return new Check(PUBLIC, "the medals are no longer shown",
		        "!document.querySelector('resultsmedals-template')?.checkVisibility()");
	}

	/** clicks the Start button on the line of the category */
	private void startCeremony(Page ceremony) {
		onLineOf(ceremony.locator("vaadin-grid-tree-toggle:text-is('" + CATEGORY_LIMIT + "'):visible").first(),
		        ceremony.locator("vaadin-grid vaadin-button:has-text('Start'):visible")).click();
		action("Medal Ceremony: click Start on the line of the category " + CATEGORY_LIMIT);
	}

	/** the first of the components of a grid that is on the same line as the cell */
	private static Locator onLineOf(Locator cell, Locator components) {
		cell.waitFor();
		BoundingBox line = cell.boundingBox();
		double middle = line.y + line.height / 2;
		return components.all().stream()
		        .filter(c -> c.boundingBox().y < middle && middle < c.boundingBox().y + c.boundingBox().height)
		        .findFirst().orElseThrow(() -> new IllegalStateException("nothing to click on the line of " + cell));
	}

	private static Check endCeremony(boolean enabled) {
		return new Check(CEREMONY, "End Medal Ceremony is " + (enabled ? "" : "not ") + "available", """
		        [...document.querySelectorAll('vaadin-button')].some(b => b.offsetWidth
		          && b.innerText.trim() === 'End Medal Ceremony' && b.hasAttribute('disabled') === %s)
		        """.formatted(!enabled));
	}

	/** the line of a medalist on the public scoreboard; total null: any total */
	private static Check medalRow(String lastName, int rank, Integer total) {
		return new Check(PUBLIC, lastName + " has rank " + rank + " for the total" + (total == null ? "" : ", " + total), """
		        (() => {
		          const board = document.querySelector('resultsmedals-template');
		          if (!board?.checkVisibility()) return false;
		          const row = [...board.shadowRoot.querySelectorAll('tr')].find(r =>
		            (r.querySelector('td.name, td .name')?.textContent || '').toUpperCase().includes(%s));
		          const cell = name => (row?.querySelector('td.' + name)?.textContent || '').trim();
		          return cell('totalRank') === '%d' && (%s === null || cell('total') === String(%s));
		        })()
		        """.formatted(js(lastName.toUpperCase()), rank, total, total));
	}

	// ------------------------------------------------------------------ checks

	/** a result already known */
	private static Check fact(String page, String description, boolean ok) {
		return new Check(page, description, ok ? "true" : "false");
	}

	private static List<Check> plus(List<Check> checks, Check... more) {
		List<Check> all = new ArrayList<>(checks);
		all.addAll(List.of(more));
		return all;
	}

	private static Check gridShows(String text) {
		return gridShows(OFFICE, text);
	}

	private static Check gridShows(String page, String text) {
		return new Check(page, "the grid shows " + text, """
		        [...document.querySelectorAll('vaadin-grid-cell-content')].some(c => c.offsetWidth
		          && c.innerText.trim().toUpperCase() === %s)
		        """.formatted(js(text.toUpperCase())));
	}

	/** the athlete is called for this attempt, with this weight, on the attempt board and on the Announcer page */
	private List<Check> onAttempt(int attempt, int weight) {
		return List.of(new Check(ATTEMPT, "on " + this.athlete + ", attempt " + attempt + ", " + weight + " kg", """
		        (() => {
		          const line = %s;
		          const weight = document.querySelector('attempt-board-template')?.shadowRoot
		            ?.querySelector('[data-testid="attempt-board-weight"]');
		          return line.toUpperCase().startsWith(%s) && line.split('|')[1].includes('%d')
		            && !!weight?.checkVisibility() && parseInt(weight.textContent) === %d;
		        })()
		        """.formatted(ATTEMPT_LINE.trim(), js(this.athlete.toUpperCase()), attempt, weight)),
		        new Check(SPEAKER, "the weight is " + weight + " kg",
		                "parseInt(document.querySelector(\"[data-testid='current-athlete-weight']\")?.innerText) === "
		                        + weight));
	}

	/** the visible athlete clocks of a page; text null: any time */
	private static Check clock(String page, boolean running, String text) {
		return new Check(page, "the clock is " + (running ? "running" : "stopped") + (text == null ? "" : " at " + text),
		        """
		        (() => {
		          const timers = %s.filter(t => t && t.checkVisibility());
		          return timers.length > 0 && timers.every(t => t.running === %s && t.currentTime > 0
		            && (%s === null || t.shadowRoot?.querySelector('#timer')?.textContent.trim() === %s));
		        })()
		        """.formatted(clockTimers(page), running, text == null ? "null" : js(text),
		                text == null ? "null" : js(text)));
	}

	private String clockText(String page) {
		return String.valueOf(page(page).evaluate("() => " + clockTimers(page)
		        + ".filter(t => t && t.checkVisibility())[0]?.shadowRoot?.querySelector('#timer')?.textContent.trim()"));
	}

	private static Check votes(String[] referees, String jury) {
		return JuryScenario.attemptVotesCheck("the decision area shows referees " + JuryScenario.colors(referees)
		        + "; jury " + jury, JuryScenario.colors(referees), jury);
	}

	private Check block(String[] referees, String jury) {
		return JuryScenario.decisionBlockReviewCheck(this.athlete, JuryScenario.colors(referees), jury);
	}

	private Check decisionBlockOutcome() {
		return JuryScenario.decisionBlockLabelCheck(this.athlete, "the jury decision");
	}

	/** the cells of the athlete's row on a scoreboard: three snatches, three clean and jerks */
	private String attemptCells(String expression) {
		return """
		        (() => {
		          const row = [...(document.querySelector('results-template')?.shadowRoot
		            ?.querySelectorAll('tr.athlete, tr[class^="athlete"]') || [])].find(r =>
		              (r.querySelector('div.name')?.textContent || '').toUpperCase().includes(%s));
		          if (!row) return false;
		          const cells = [...row.children].filter(c => /\\b(good|fail|request|empty)\\b/.test(c.className));
		          return %s;
		        })()
		        """.formatted(js(this.athlete.toUpperCase()), expression);
	}

	private Check cell(String page, int n, String status, int weight) {
		return new Check(page, "lift " + n + " is " + status + ", " + weight + " kg", attemptCells(
		        "cells.length === 6 && cells[%d].classList.contains(%s) && cells[%d].textContent.includes('%d')"
		                .formatted(n - 1, js(status), n - 1, weight)));
	}

	/** the line of the warm-up scoreboard with the session, the lift and the number of attempts done */
	private static Check sessionLine(String text) {
		return new Check(SCOREBOARD, "the session line is " + text, """
		        (document.querySelector('results-template')?.shadowRoot?.querySelector('#groupDiv')?.innerText || '')
		          .replace(/\\s+/g, ' ').trim() === %s
		        """.formatted(js(text)));
	}

	/** the weight of a lift that has not been taken */
	private Check requested(String page, int n, int weight) {
		return new Check(page, "lift " + n + " is requested at " + weight + " kg", attemptCells(
		        "cells.length === 6 && !/\\b(good|fail)\\b/.test(cells[%d].className) && cells[%d].textContent.trim() === '%d'"
		                .formatted(n - 1, n - 1, weight)));
	}

	private Check total(String page, int total) {
		return new Check(page, "the total is " + total, attemptCells(
		        "(row.querySelector('td.total')?.textContent || '').trim() === '" + total + "'"));
	}

	/** the scoreboard has an athlete of the next session and no longer the one of the session */
	private Check nextSessionShown(String page) {
		return new Check(page, "the athletes of session " + NEXT_SESSION + " are shown", """
		        (() => {
		          const boards = [...document.querySelectorAll('*')].filter(e => e.shadowRoot && e.checkVisibility());
		          const names = boards.flatMap(b => [...b.shadowRoot.querySelectorAll('.name')])
		            .filter(n => n.checkVisibility()).map(n => n.textContent.toUpperCase());
		          return names.some(n => n.includes(%s)) && !names.some(n => n.includes(%s));
		        })()
		        """.formatted(js(NEXT_SESSION_ATHLETE.toUpperCase()), js(this.athlete.toUpperCase())));
	}

	/** reads the break timers twice: they must have gone down by the time elapsed */
	private List<Check> countsDown(int seconds, String... boards) throws Exception {
		List<Double> before = new ArrayList<>();
		for (String board : boards) {
			before.add(breakTime(board));
		}
		pause(seconds * 1000);
		List<Check> checks = new ArrayList<>();
		for (int i = 0; i < boards.length; i++) {
			double after = breakTime(boards[i]);
			double elapsed = before.get(i) - after;
			checks.add(fact(boards[i], String.format(Locale.ROOT,
			        "the break timer is running: %.1f s left, then %.1f s left %d seconds later", before.get(i), after,
			        seconds), after > 0 && Math.abs(elapsed - seconds) < 1));
		}
		return checks;
	}

	/**
	 * The seconds left on the break timer of a board, -1 if none is shown and running. During the medals the scoreboard
	 * has it only in its bottom block.
	 */
	private double breakTime(String page) {
		return ((Number) page(page).evaluate("""
		        () => {
		          const board = document.querySelector('%s')?.shadowRoot;
		          const timer = ['#breakTimer', '#decisionSectionBreakTimer'].map(id => board?.querySelector(id))
		            .find(t => t?.checkVisibility() && t.running === true);
		          return timer ? timer.currentTime : -1;
		        }
		        """.formatted(template(page)))).doubleValue();
	}

	/** the check holds now and still does a few seconds later */
	private List<Check> lasts(Check check, int seconds) throws Exception {
		boolean first = holds(check);
		pause(seconds * 1000);
		return List.of(fact(check.page(), check.description() + ", " + seconds + " seconds earlier", first), check);
	}

	private static String template(String page) {
		return ATTEMPT.equals(page) ? "attempt-board-template" : "results-template";
	}

	/** neither of the two places of the break timer has it */
	private static Check noBreakTimer(String page) {
		return new Check(page, "no break timer is shown", """
		        ['#breakTimer', '#decisionSectionBreakTimer'].every(id =>
		          !document.querySelector('%s')?.shadowRoot?.querySelector(id)?.checkVisibility())
		        """.formatted(template(page)));
	}

	private static Check breakTimer(String page, boolean shown) {
		return new Check(page, shown ? "the break is counting down" : "the break is no longer shown", """
		        (() => {
		          const t = document.querySelector('%s')?.shadowRoot?.querySelector('#breakTimer');
		          const shown = !!t && t.checkVisibility();
		          return %s;
		        })()
		        """.formatted(template(page), shown ? "shown && t.running === true && t.currentTime > 60" : "!shown"));
	}

	/** waits for the check to hold */
	private boolean holds(Check check) {
		try {
			page(check.page()).waitForFunction("() => " + check.predicate(), null,
			        new Page.WaitForFunctionOptions().setTimeout(5_000));
			return true;
		} catch (PlaywrightException e) {
			return false;
		}
	}

	// ------------------------------------------------------------------ devices, pages and documents

	private void referees(String[] decisions) throws Exception {
		for (int r = 1; r <= decisions.length; r++) {
			publish("owlcms/refbox/decision/A", r + " " + decisions[r - 1]);
		}
	}

	private void jurors(String[] decisions) throws Exception {
		for (int j = 1; j <= decisions.length; j++) {
			publish("owlcms/jurybox/juryMember/decision/A", j + " " + decisions[j - 1]);
		}
	}

	private void publish(String topic, String payload) throws Exception {
		this.mqtt.publish(topic, new MqttMessage(payload.getBytes(StandardCharsets.UTF_8)));
		action("MQTT " + topic + " " + payload);
		pause(100);
	}

	private Page page(String name) {
		return this.pages.get(name);
	}

	private void open(Browser browser, String name, String path, int width, int height) {
		Page page = JuryScenario.newPage(browser, width, height);
		watch(name, page);
		navigate(page, this.base + "/" + path);
	}

	/** makes the page known to the report, with its errors */
	private void watch(String name, Page page) {
		page.onConsoleMessage(m -> {
			if ("error".equals(m.type())) {
				browserError(name, "console: " + m.text());
			}
		});
		page.onPageError(e -> browserError(name, "JavaScript: " + e));
		page.onResponse(r -> {
			if (r.status() >= 400) {
				browserError(name, "HTTP " + r.status() + " " + r.url());
			}
		});
		this.pages.put(name, page);
	}

	private void browserError(String page, String text) {
		if (!this.closing) {
			this.browserErrors.add(PAGE_TITLES.get(page) + ", after stage " + this.rows.size() + ": " + text);
		}
	}

	private static void navigate(Page page, String url) {
		page.navigate(url);
		page.waitForLoadState(LoadState.NETWORKIDLE);
	}

	private void clickButton(String page, String text) {
		page(page).locator("vaadin-button:has-text('" + text + "'):visible").first().click();
		action(PAGE_TITLES.get(page) + ": click " + text);
	}

	private static Locator formField(Page page, String label) {
		return page.locator("vaadin-form-item:visible").filter(new Locator.FilterOptions()
		        .setHas(page.locator("div:text-is(\"" + label + "\")"))).locator("input").first();
	}

	private void fill(Page page, String label, String value) {
		Locator input = formField(page, label);
		input.click();
		input.selectText();
		input.pressSequentially(value);
		input.press("Tab");
		page.waitForTimeout(500);
		action(label + ": " + value);
	}

	private Path download(Page page, String button, String template, String file) throws IOException {
		page.locator("vaadin-button:text-is('" + button + "'):visible").first().click();
		page.locator("vaadin-dialog vaadin-combo-box:visible").last().click();
		page.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName(template).setExact(true)).first().click();
		page.waitForTimeout(500);
		// some dialogs have no template to start with, and show the button once there is one
		Locator downloadButton = page.locator("vaadin-button:text-is('Download'):visible").last();
		downloadButton.waitFor();
		action(button + ": template " + template);
		step(button + " dialog", "A template is selected and Download is available.", List.of(OFFICE),
		        List.of(new Check(OFFICE, "Download is enabled", """
		                [...document.querySelectorAll('vaadin-button')].some(b => b.offsetWidth
		                  && b.innerText.trim() === 'Download' && !b.hasAttribute('disabled'))
		                """)));
		Download download = page.waitForDownload(downloadButton::click);
		Path target = this.out.resolve(file);
		download.saveAs(target);
		action("Click " + button + ", then Download: " + download.suggestedFilename());
		return target;
	}

	/** every text and number of the workbook */
	private static TreeSet<String> workbookValues(Path workbook) throws IOException {
		TreeSet<String> values = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		Pattern value = Pattern.compile("<(v|t)(?: [^>]*)?>([^<]*)</\\1>");
		try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(workbook))) {
			for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
				if (entry.getName().equals("xl/sharedStrings.xml") || entry.getName().startsWith("xl/worksheets/sheet")) {
					value.matcher(new String(zip.readAllBytes(), StandardCharsets.UTF_8)).results()
					        .forEach(m -> values.add(m.group(2).trim()));
				}
			}
		}
		return values;
	}

	private static Check contains(Path workbook, TreeSet<String> values, String expected) {
		return fact(OFFICE, workbook.getFileName() + " has " + expected, has(values, expected));
	}

	private static boolean has(TreeSet<String> values, String expected) {
		return values.stream().anyMatch(v -> v.equalsIgnoreCase(expected) || sameNumber(v, expected)
		        || Arrays.asList(v.toUpperCase().split("[\\s,]+")).contains(expected.toUpperCase()));
	}

	private static boolean sameNumber(String a, String b) {
		try {
			return Math.abs(Double.parseDouble(a) - Double.parseDouble(b)) < 0.0001;
		} catch (NumberFormatException e) {
			return false;
		}
	}

	// ------------------------------------------------------------------ report

	private void action(String description) {
		this.actions.add(description);
		System.out.println("  " + description);
	}

	private void step(String title, String expected, List<String> shown, List<Check> checks) throws IOException {
		int number = this.rows.size() + 1;
		System.out.println(number + ". " + title);
		// the screens are captured once they show what is expected, or at the first check that fails
		Map<String, String> shots = null;
		List<String> results = new ArrayList<>();
		List<Check> all = new ArrayList<>(checks);
		for (String page : shown) {
			all.add(new Check(page, "no Vaadin error message", "!document.querySelector('.v-system-error')"));
		}
		for (Check check : all) {
			boolean ok = holds(check);
			String line = (ok ? "PASS " : "FAIL ") + PAGE_TITLES.get(check.page()) + ": " + check.description();
			if (!ok) {
				this.failures++;
				if (shots == null) {
					shots = capture(number, shown);
				}
			}
			if (!ok || checks.contains(check)) {
				results.add(line);
				System.out.println("     " + line);
			}
		}
		if (shots == null) {
			shots = capture(number, shown);
		}
		this.rows.add(new Row(number, title, expected, this.actions, results, shots));
		this.actions = new ArrayList<>();
	}

	private Map<String, String> capture(int number, List<String> shown) {
		Map<String, String> shots = new LinkedHashMap<>();
		for (String name : shown) {
			if (page(name) != null) {
				String file = String.format("%02d-%s.png", number, name);
				// the current athlete blinks on the scoreboards: without this, some screenshots miss the name
				page(name).screenshot(new Page.ScreenshotOptions().setPath(this.out.resolve(file))
				        .setAnimations(ScreenshotAnimations.DISABLED));
				shots.put(name, file);
			}
		}
		return shots;
	}

	private void aborted(Exception e) {
		this.failures++;
		// the stack of the Playwright driver and its repeated attempts say nothing more
		String reason = e.toString().replaceAll("(?s)\\s+name='.*?Call log:", "").lines().limit(6)
		        .collect(Collectors.joining("\n"));
		System.err.println("FAIL " + reason);
		int number = this.rows.size() + 1;
		Map<String, String> shots = new LinkedHashMap<>();
		try {
			shots = capture(number, List.copyOf(this.pages.keySet()));
		} catch (PlaywrightException captureFailure) {
			System.err.println("cannot capture the screens: " + captureFailure);
		}
		this.rows.add(new Row(number, "Check aborted", "Every stage must complete.", this.actions,
		        List.of("FAIL " + reason), shots));
	}

	/** what the browsers and the server reported during the run */
	private void errorsRow() throws IOException {
		List<String> results = new ArrayList<>();
		synchronized (this.browserErrors) {
			this.browserErrors.forEach(e -> results.add("FAIL " + e));
		}
		if (results.isEmpty()) {
			results.add("PASS no error in the browser consoles, no failed request");
		}
		List<String> serverErrors;
		try (var lines = Files.lines(Path.of(this.options.get("server-log")))) {
			serverErrors = lines.map(l -> l.replaceAll("\\u001B\\[[0-9;]*m", ""))
			        .filter(l -> SERVER_ERROR.matcher(l).find()).map(l -> "FAIL server log: " + l).toList();
		}
		results.addAll(serverErrors.isEmpty() ? List.of("PASS no ERROR line in the server log") : serverErrors);
		this.failures += (int) results.stream().filter(r -> r.startsWith("FAIL")).count();
		results.forEach(r -> System.out.println("     " + r));
		this.rows.add(new Row(this.rows.size() + 1, "Browser and server errors", "None.", List.of(), results, Map.of()));
	}

	private void writeReport() throws IOException {
		StringBuilder sb = new StringBuilder("""
		        <!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><title>Vaadin check</title><style>
		        body{font-family:sans-serif;margin:1.5em;background:#f6f7f9;color:#1c2530}
		        h1{margin:0 0 .2em}h2{margin:0;font-size:1.15em}a{color:#1a5fb4}
		        nav{columns:22em;margin:1em 0}nav a{display:block;padding:1px 0;text-decoration:none}
		        section{background:#fff;border:1px solid #d5dae1;border-radius:6px;padding:1em;margin:1em 0}
		        .pass{color:#1d7a3a}.fail{color:#c00;font-weight:bold}ul{margin:.4em 0;padding-left:1.2em}
		        .shots{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:10px;margin-top:.8em}
		        figure{margin:0}
		        figcaption{font-size:.85em;margin-bottom:3px}figure img{width:100%;border:1px solid #888;cursor:zoom-in}
		        #viewer{display:none;position:fixed;inset:0;background:rgba(0,0,0,.92);text-align:center;z-index:9}
		        #viewer img{max-width:98vw;max-height:91vh}#caption{color:#fff;padding:8px}
		        </style></head><body>
		        """);
		sb.append("<h1>OWLCMS on Vaadin ").append(esc(this.options.getOrDefault("vaadin", "?"))).append("</h1><p>")
		        .append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
		        .append(". <b class='").append(this.failures == 0 ? "pass'>All checks passed" : "fail'>" + this.failures
		                + " check(s) failed").append("</b></p><nav>");
		for (Row row : this.rows) {
			boolean ok = row.checks().stream().noneMatch(c -> c.startsWith("FAIL"));
			sb.append("<a class='").append(ok ? "pass" : "fail").append("' href='#s").append(row.number()).append("'>")
			        .append(row.number()).append(". ").append(esc(row.title())).append(ok ? "" : " (failed)")
			        .append("</a>");
		}
		sb.append("</nav>");
		for (Row row : this.rows) {
			sb.append("<section id='s").append(row.number()).append("'><h2>").append(row.number()).append(". ")
			        .append(esc(row.title())).append("</h2><p>").append(esc(row.expected())).append("</p><ul>");
			row.checks().forEach(c -> sb.append("<li class='").append(c.startsWith("PASS") ? "pass" : "fail")
			        .append("'>").append(esc(c)).append("</li>"));
			sb.append("</ul>");
			if (!row.actions().isEmpty()) {
				sb.append("<details><summary>Actions before this stage</summary><ul>");
				row.actions().forEach(a -> sb.append("<li>").append(esc(a)).append("</li>"));
				sb.append("</ul></details>");
			}
			sb.append("<div class='shots'>");
			row.shots().forEach((page, file) -> sb.append("<figure><figcaption>")
			        .append(esc(PAGE_TITLES.get(page))).append("</figcaption><img src='")
			        .append(file).append("' alt='").append(esc(PAGE_TITLES.get(page))).append("' data-title='")
			        .append(esc(row.number() + ". " + row.title())).append("'></figure>"));
			sb.append("</div></section>");
		}
		sb.append("""
		        <div id="viewer"><div id="caption"></div><img id="big" alt=""></div><script>
		        const images=[...document.querySelectorAll('figure img')],viewer=document.getElementById('viewer');
		        let current=0;
		        function show(i){if(i<0||i>=images.length)return;current=i;const im=images[i];
		          document.getElementById('big').src=im.src;
		          document.getElementById('caption').textContent=im.dataset.title+' \\u2014 '+im.alt
		            +'   (left/right: previous/next screen, up/down: same screen in another stage, Esc: close)';
		          viewer.style.display='block';}
		        function same(d){for(let i=current+d;i>=0&&i<images.length;i+=d)
		          if(images[i].alt===images[current].alt)return show(i);}
		        images.forEach((im,i)=>im.onclick=()=>show(i));viewer.onclick=()=>viewer.style.display='none';
		        document.onkeydown=e=>{if(viewer.style.display!=='block')return;
		          const f={Escape:()=>viewer.style.display='none',ArrowRight:()=>show(current+1),
		            ArrowLeft:()=>show(current-1),ArrowDown:()=>same(1),ArrowUp:()=>same(-1)}[e.key];
		          if(f){f();e.preventDefault();}};
		        </script></body></html>
		        """);
		Files.writeString(this.out.resolve("index.html"), sb.toString(), StandardCharsets.UTF_8);
	}
}
