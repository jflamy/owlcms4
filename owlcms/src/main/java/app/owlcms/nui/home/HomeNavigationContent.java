/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.home;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.MessageFormat;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

import org.apache.http.conn.util.InetAddressUtils;
import org.apache.maven.artifact.versioning.ComparableVersion;
import org.slf4j.LoggerFactory;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.github.appreciated.css.grid.GridLayoutComponent.AutoFlow;
import com.github.appreciated.css.grid.GridLayoutComponent.Overflow;
import com.github.appreciated.css.grid.sizes.Flex;
import com.github.appreciated.css.grid.sizes.Length;
import com.github.appreciated.css.grid.sizes.MinMax;
import com.github.appreciated.css.grid.sizes.Repeat;
import com.github.appreciated.layout.FlexibleGridLayout;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Hr;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.orderedlayout.BoxSizing;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.QueryParameters;
import app.owlcms.access.AuthenticatedPage;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.VaadinService;

import app.owlcms.apputils.DebugUtils;
import app.owlcms.access.AccessUi;
import app.owlcms.access.AccountLandingPolicy;
import app.owlcms.access.Principal;
import app.owlcms.apputils.queryparameters.FOPParameters;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.nui.admin.AdminView;
import app.owlcms.nui.displays.DisplayNavigationContent;
import app.owlcms.nui.displays.VideoNavigationContent;
import app.owlcms.nui.home.navigation.JuryNavigationContent;
import app.owlcms.nui.lifting.CompetitionDirectorContent;
import app.owlcms.nui.lifting.LiftingNavigationContent;
import app.owlcms.nui.preparation.PreparationNavigationContent;
import app.owlcms.nui.results.ResultsNavigationContent;
import app.owlcms.nui.shared.BaseNavigationContent;
import app.owlcms.nui.shared.IwfComplianceDisplay;
import app.owlcms.nui.shared.NavigationPage;
import app.owlcms.nui.shared.OwlcmsLayout;
import app.owlcms.utils.IPInterfaceUtils;
import app.owlcms.utils.MdnsResponder;
import app.owlcms.utils.StartupUtils;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;

/**
 * The Class HomeNavigationContent.
 */
/**
 * @author owlcms
 *
 */
@SuppressWarnings("serial")
@AuthenticatedPage
@Route(value = "home", layout = OwlcmsLayout.class)
public class HomeNavigationContent extends BaseNavigationContent implements NavigationPage, HasDynamicTitle {

	private record VersionCheckResult(String referenceVersion, int comparison) {
	}
	private static final String USAGE_STR = "usageStr";
	final private static Logger logger = (Logger) LoggerFactory.getLogger(HomeNavigationContent.class);

	static {
		logger.setLevel(Level.INFO);
	}

	private static final String REPO_OWNER = "jflamy";
	private static final String REPO_NAME = "owlcms4";
	private static final String GITHUB_RAW_URL = "https://raw.githubusercontent.com/" + REPO_OWNER + "/" + REPO_NAME + "/master/";
	/**
	 * The oldest control panel this version of OWLCMS works with: it gives OWLCMS a new token at each launch. Naming a
	 * prerelease tells users of a stable control panel that they need the prerelease.
	 */
	static final String MIN_CONTROL_PANEL_VERSION = "3.10.0-alpha02";
	private static final String CONTROL_PANEL_RELEASES = "https://github.com/owlcms/owlcms-controlpanel/releases";
	private static LocalDateTime motdEmitted = LocalDateTime.MIN;
	/** Shared: each HttpClient carries its own connection pool and threads, and is never closed. */
	private static final HttpClient githubClient = HttpClient.newBuilder()
	        .connectTimeout(Duration.ofSeconds(2))
	        .build();
	private static final ObjectMapper objectMapper = new ObjectMapper();
	static boolean localFileTesting = false;
	/** @return the notice to show when the control panel is too old for this version of OWLCMS, else null */
	public static String checkControlPanelVersion(String curVer, Locale locale) {
		if (!isControlPanelTooOld(curVer)) {
			return null;
		}
		logger./**/warn("control panel {} is too old, this version of OWLCMS requires {}", curVer, MIN_CONTROL_PANEL_VERSION);
		return "<div><b>\u26A0 " + Translator.translate("CheckVersion.ControlPanelRequired", locale,
		        MIN_CONTROL_PANEL_VERSION, curVer) + "</b> <a href=\"" + CONTROL_PANEL_RELEASES + "\">"
		        + CONTROL_PANEL_RELEASES + "</a></div>";
	}
	public static String getMotd(String fileName) {
		// testing
		if (localFileTesting) {
			try {
				Path parentDir = Paths.get("").toAbsolutePath().getParent();
				Path filePath = parentDir.resolve(fileName);
				return new String(java.nio.file.Files.readAllBytes(filePath));
			} catch (IOException e) {
				return null;
			}
		}

		if (LocalDateTime.now().minusHours(1).isBefore(motdEmitted)) {
			return null;
		}
		motdEmitted = LocalDateTime.now();
		HttpRequest request = HttpRequest.newBuilder()
		        .uri(URI.create(GITHUB_RAW_URL + fileName))
		        .timeout(Duration.ofSeconds(2))
		        .build();

		try {
			HttpResponse<String> response = githubClient.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() != 200) {
				throw new IOException("Unexpected code " + response.statusCode());
			}
			return response.body();
		} catch (Exception e) {
			logger.debug("Error fetching motd: {} {}", e.getMessage(), request.uri());
			return null;
		}
	}
	/**
	 * Navigation crudGrid.
	 *
	 * @param items the items
	 * @return the flexible crudGrid layout
	 */
	public static FlexibleGridLayout navigationGrid(Component... items) {
		FlexibleGridLayout layout = new FlexibleGridLayout();
		layout.withColumns(Repeat.RepeatMode.AUTO_FILL, new MinMax(new Length("300px"), new Flex(1)))
		        .withAutoRows(new Length("1fr")).withItems(items)
		        .withOverflow(Overflow.AUTO).withAutoFlow(AutoFlow.ROW).withMargin(false).withPadding(true)
		        .withSpacing(false);
		layout.getContent().setGap(new Length("0.5em"), new Length("1.0em"));
		layout.setSizeUndefined();
		layout.setWidth("80%");
		layout.setBoxSizing(BoxSizing.BORDER_BOX);
		layout.setPadding(true);
		layout.getElement().getStyle().set("padding-right", "1em");
		return layout;
	}
	/**
	 * The jury accounts have a home page of their own, on the platform chosen at login.
	 *
	 * @return true if the navigation was forwarded there
	 */
	static boolean forwardToJuryHome(BeforeEnterEvent event, Principal principal) {
		if (!AccountLandingPolicy.homePage(principal).isJury()) {
			return false;
		}
		event.forwardTo(JuryNavigationContent.class, principal.loginPlatform() != null
		        ? QueryParameters.simple(Map.of(FOPParameters.FOP, principal.loginPlatform()))
		        : QueryParameters.empty());
		return true;
	}

	/** @return true if the control panel version is older than the one this version of OWLCMS requires */
	static boolean isControlPanelTooOld(String curVer) {
		String current = curVer.strip();
		if (current.startsWith("v")) {
			current = current.substring(1);
		}
		// a release requirement also accepts its prereleases and development builds; a prerelease is compared as is
		String minimum = MIN_CONTROL_PANEL_VERSION.contains("-") ? MIN_CONTROL_PANEL_VERSION
		        : MIN_CONTROL_PANEL_VERSION + "-alpha00";
		return new ComparableVersion(current).compareTo(new ComparableVersion(minimum)) < 0;
	}
	String INFO = Translator.translate("About");
	String PREPARE_COMPETITION = Translator.translate("PrepareCompetition");

	String RESULT_DOCUMENTS = Translator.translate("Results");
	
	String RUN_LIFTING_GROUP = Translator.translate("RunLiftingGroup");

	String VIDEO_STREAMING = Translator.translate("VideoStreaming");

	String START_DISPLAYS = Translator.translate("StartDisplays");

	Map<String, List<String>> urlParameterMap = new HashMap<>();

	String currentVersionString = "";

	private Div versionPlaceholder;

	private Div releaseNoticePlaceholder;

	private Div motdPlaceholder;
	private Div controlPanelVersionPlaceholder;
	private UnorderedList urlList;
	private String remoteAddr;
	private String motdFileName;
	private String launcherVersion;
	/**
	 * Instantiates a new main navigation content.
	 */
	public HomeNavigationContent() {
		OwlcmsFactory.waitDBInitialized();
		VerticalLayout intro = buildIntro();
		intro.setSpacing(false);

		Button prepare = new Button(this.PREPARE_COMPETITION,
		        buttonClickEvent -> UI.getCurrent().navigate(PreparationNavigationContent.class));
		Button displays = new Button(this.START_DISPLAYS,
		        buttonClickEvent -> UI.getCurrent().navigate(DisplayNavigationContent.class));
		Button video = new Button(this.VIDEO_STREAMING,
		        buttonClickEvent -> UI.getCurrent().navigate(VideoNavigationContent.class));
		Button lifting = new Button(this.RUN_LIFTING_GROUP,
		        buttonClickEvent -> UI.getCurrent().navigate(LiftingNavigationContent.class));
		Button documents = new Button(this.RESULT_DOCUMENTS,
		        buttonClickEvent -> UI.getCurrent().navigate(ResultsNavigationContent.class));
		prepare.setVisible(AccessUi.canOpen(getPrincipal(), PreparationNavigationContent.class, OwlcmsSession.getFop()));
		displays.setVisible(AccessUi.canOpen(getPrincipal(), DisplayNavigationContent.class, OwlcmsSession.getFop()));
		video.setVisible(AccessUi.canOpen(getPrincipal(), VideoNavigationContent.class, OwlcmsSession.getFop()));
		lifting.setVisible(AccessUi.canOpen(getPrincipal(), LiftingNavigationContent.class, OwlcmsSession.getFop()));
		documents.setVisible(AccessUi.canOpen(getPrincipal(), ResultsNavigationContent.class, OwlcmsSession.getFop()));

		FlexibleGridLayout grid = HomeNavigationContent.navigationGrid(prepare, lifting, displays, video, documents);
		fillH(intro, this);
		fillH(grid, this);

		DebugUtils.gc();
	}

	@Override
	public void beforeEnter(BeforeEnterEvent event) {
		forwardToJuryHome(event, getPrincipal());
	}

	@Override
	public String getMenuTitle() {
		return Translator.translate("OWLCMS_Top");
	}
	/**
	 * @see app.owlcms.nui.shared.BaseNavigationContent#getPageTitle()
	 */
	@Override
	public String getPageTitle() {
		return Translator.translate("OWLCMS_Top");
	}

	/**
	 * @see app.owlcms.apputils.queryparameters.FOPParameters#isIgnoreFopFromURL()
	 */
	@Override
	public boolean isIgnoreFopFromURL() {
		return true;
	}

	/**
	 * @see app.owlcms.nui.shared.BaseNavigationContent#createMenuBarFopField(java.lang.String, java.lang.String)
	 */
	@Override
	protected HorizontalLayout createMenuBarFopField(String label, String placeHolder) {
		return null;
	}

	@Override
	protected void onAttach(AttachEvent attachEvent) {
		super.onAttach(attachEvent);
		UI ui = attachEvent.getUI();
		// the language chosen on the page is kept in the session, not in the UI
		Locale locale = OwlcmsSession.getLocale();
		String version = this.currentVersionString;
		VaadinService.getCurrent().getExecutor().execute(() -> {
			String notice = ReleaseNotice.read(version, locale);
			if (notice == null || !ui.isAttached()) {
				return;
			}
			try {
				ui.access(() -> {
					if (isAttached()) {
						showReleaseNotice(ReleaseNotice.kind(version), notice);
					}
				});
			} catch (UIDetachedException ignored) {
				// The UI detached after the attachment check; discard the notice.
			}
		});
		VaadinService.getCurrent().getExecutor().execute(() -> {
			VersionCheckResult versionResult = checkVersion();
			String motd = getMotd(this.motdFileName);
			String controlPanelVersion = this.launcherVersion == null ? null
			        : checkControlPanelVersion(this.launcherVersion, locale);
			if (!ui.isAttached()) {
				return;
			}
			try {
				ui.access(() -> {
					if (!isAttached()) {
						return;
					}
					if (versionResult != null) {
						this.versionPlaceholder.removeAll();
						this.versionPlaceholder.add(formatVersion(versionResult, locale, this.remoteAddr));
					}
					if (motd != null && !motd.isBlank()) {
						this.motdPlaceholder.removeAll();
						this.motdPlaceholder.add(new Hr(), new Html(motd));
					}
					if (controlPanelVersion != null && !controlPanelVersion.isBlank()) {
						this.controlPanelVersionPlaceholder.removeAll();
						this.controlPanelVersionPlaceholder.add(new Hr(), new Html(controlPanelVersion));
					}
				});
			} catch (UIDetachedException ignored) {
				// The UI detached after the attachment check; discard the completed results.
			}
		});
		// the name search takes a few seconds after startup; show the name once it is known
		MdnsResponder.registration().thenAcceptAsync(hostName -> {
			if (hostName == null || !ui.isAttached()) {
				return;
			}
			try {
				ui.access(() -> {
					if (isAttached()) {
						showMdnsUrl(mdnsUrl(hostName));
					}
				});
			} catch (UIDetachedException ignored) {
				// The UI detached after the attachment check; discard the name.
			}
		}, VaadinService.getCurrent().getExecutor());
	}
	private VerticalLayout buildIntro() {
		this.currentVersionString = OwlcmsFactory.getVersion();
		this.versionPlaceholder = new Div();
		if (OwlcmsSession.getAttribute(USAGE_STR) == null) {
			logUsage(UI.getCurrent().getLocale());
		}

		this.launcherVersion = System.getenv("OWLCMS_CONTROLPANEL");
		if (this.launcherVersion == null) {
			this.launcherVersion = System.getenv("OWLCMS_LAUNCHER");
		}
		VaadinRequest currentRequest = VaadinRequest.getCurrent();
		if (currentRequest != null) {
			this.remoteAddr = currentRequest.getRemoteAddr();
		}

		VerticalLayout intro = new VerticalLayout();
		intro.setSpacing(false);
		intro.setId("homeIntro");
		IPInterfaceUtils urlFinder = new IPInterfaceUtils();
		urlFinder.checkRequest();
		addP(intro, Translator.translate("SystemURL"));
		UnorderedList ul = new UnorderedList();
		this.urlList = ul;
		String hostName = MdnsResponder.getRegisteredHostName();
		String mdnsUrl = hostName == null ? null : mdnsUrl(hostName);
		if (mdnsUrl != null) {
			ul.add(new ListItem(new Anchor(mdnsUrl, mdnsUrl)));
		}
		ArrayList<String> recommended = urlFinder.getRecommended();
		for (String url : recommended) {
			// recommended echoes the Host header; skip it when it is the mDNS name already shown
			if (url.equals(mdnsUrl)) {
				continue;
			}
			ul.add(new ListItem(new Anchor(url, url)));
		}
		ArrayList<String> wired = urlFinder.getWired();
		for (String url : wired) {
			ul.add(new ListItem(new Anchor(url, url), new NativeLabel(Translator.translate("Wired"))));
		}
		ArrayList<String> wireless = urlFinder.getWireless();
		for (String url : wireless) {
			ul.add(new ListItem(new Anchor(url, url), new NativeLabel(Translator.translate("Wireless"))));
		}
		ArrayList<String> networking = urlFinder.getNetworking();
		for (String url : networking) {
			ul.add(new ListItem(new Anchor(url, url), new NativeLabel("")));
		}
		var addresses = new ArrayList<String>();
		addresses.addAll(recommended);
		addresses.addAll(wired);
		addresses.addAll(wireless);
		addresses.addAll(networking);
		if (addresses.isEmpty()) {
			for (String url : urlFinder.getLocalUrl()) {
				ul.add(new ListItem(new Anchor(url, url), new NativeLabel(Translator.translate("LocalComputer"))));
			}
		}
		intro.add(ul);
		intro.add(this.versionPlaceholder);
		this.releaseNoticePlaceholder = new Div();
		intro.add(this.releaseNoticePlaceholder);

		var osName = System.getProperty("os.name");
		if (osName.startsWith("Windows") || osName.startsWith("windows")) {
			osName = "windows";
		} else if (osName.startsWith("Mac") || osName.startsWith("mac")) {
			osName = "macos";
		} else if (osName.startsWith("Linux") || osName.startsWith("linux")) {
			osName = "linux";
		}
		if (osName.equals("Linux") && !JPAService.isLocalDb()) {
			osName = "cloud";
		}

		this.motdFileName = osName + ".html";
		this.motdPlaceholder = new Div();
		intro.add(this.motdPlaceholder);
		if (this.launcherVersion != null) {
			this.controlPanelVersionPlaceholder = new Div();
			intro.add(this.controlPanelVersionPlaceholder);
		}
		// the administrators and the competition supervisor are told when IWF requirements are not met
		if (AccessUi.canOpen(getPrincipal(), AdminView.class, null)
		        || AccessUi.canOpen(getPrincipal(), CompetitionDirectorContent.class, OwlcmsSession.getFop())) {
			IwfComplianceDisplay.warning().ifPresent(intro::add);
		}

		this.versionPlaceholder.getStyle().set("margin-bottom", "1ex");
		Hr hr = new Hr();
		hr.getStyle().set("margin-bottom", "2ex");
		intro.add(hr);
		Div homeInstructions = new Div();
		homeInstructions.addClassName("homeInstructions");
		homeInstructions.add(new NativeLabel(Translator.translate("LeftMenuNavigate").replace("<ul>", "")));
		UnorderedList instructionsList = new UnorderedList();
		String[] instructionTexts = {
		        Translator.translate("PrepareCompatition_description", this.PREPARE_COMPETITION),
		        Translator.translate("RunLiftingGroup_description", this.RUN_LIFTING_GROUP),
		        Translator.translate("StartDisplays_description", this.START_DISPLAYS),
		        Translator.translate("VideoStreaming_description", this.VIDEO_STREAMING),
		        Translator.translate("CompetitionDocuments_description", this.RESULT_DOCUMENTS)
		};
		for (String instructionText : instructionTexts) {
			ListItem instruction = new ListItem();
			instruction.getElement().setProperty("innerHTML", instructionText.replace("<li>", "").replace("</li>", ""));
			instructionsList.add(instruction);
		}
		homeInstructions.add(instructionsList);
		intro.add(homeInstructions);
		intro.getStyle().set("margin-bottom", "-1em");
		return intro;
	}

	private VersionCheckResult checkVersion() {
		String apiUrl = this.currentVersionString.contains("-")
		        ? "https://api.github.com/repos/owlcms/prereleases/releases"
		        : "https://api.github.com/repos/owlcms/releases/releases";
		// the request timeout aborts the exchange; CompletableFuture.orTimeout would leave it running.
		HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl))
		        .header("Accept", "application/vnd.github.v3+json")
		        .timeout(Duration.ofSeconds(3))
		        .build();
		try {
			HttpResponse<String> response = githubClient.send(request, BodyHandlers.ofString());
			if (response.statusCode() != 200) {
				throw new IllegalStateException("Unexpected code " + response.statusCode());
			}
			JsonNode releases = objectMapper.readTree(response.body());
			if (!releases.isArray() || releases.isEmpty()) {
				throw new IllegalStateException("no releases returned");
			}
			List<ComparableVersion> versions = new ArrayList<>();
			for (JsonNode release : releases) {
				versions.add(new ComparableVersion(release.get("tag_name").asString()));
			}
			versions.sort((v1, v2) -> v2.compareTo(v1)); // Sort in descending order
			String referenceVersion = versions.get(0).toString();
			ComparableVersion currentVersion = new ComparableVersion(this.currentVersionString);
			int versionComparison = currentVersion.compareTo(new ComparableVersion(referenceVersion));
			if (referenceVersion.contains("-alpha")) {
				versionComparison = 0;
			}
			return new VersionCheckResult(referenceVersion, versionComparison);
		} catch (Exception e) {
			logger.warn("version check failed for {} : {} {}", request.uri(), e.getClass().getSimpleName(),
			        e.getMessage());
			return null;
		}
	}

	private Html formatVersion(VersionCheckResult result, Locale locale, String remoteAddr) {
		String runningMsg = Translator.translate("CheckVersion.running", locale, this.currentVersionString);

		// Escape curly braces for MessageFormat - already translated strings shouldn't be re-interpreted
		String referenceVersionMsg = Translator.translate(
		        "CheckVersion.reference" + (result.referenceVersion().contains("-") ? "Prerelease" : "Stable"),
		        locale, result.referenceVersion()).replace("{", "'{'").replace("}", "'}'");

		String okVersionMsg = Translator.translate("CheckVersion.ok", locale);

		String behindVersionMsg = Translator.translate("CheckVersion.behind", locale);

		String owlcmsLauncher = this.launcherVersion;

		if (JPAService.isLocalDb() && remoteAddr != null) {
			InetAddress inetAddress;
			try {
				inetAddress = InetAddress.getByName(remoteAddr);
				if (inetAddress.isLoopbackAddress()) {
					if (owlcmsLauncher != null && !owlcmsLauncher.isBlank()) {
						String controlPanelUpdate = Translator.translate("CheckVersion.ControlPanelUpdate", locale);
						if (controlPanelUpdate != null && !controlPanelUpdate.isBlank()
						        && !"#ERROR!".contentEquals(controlPanelUpdate)) {
							behindVersionMsg = "<b>" + controlPanelUpdate + "</b>";
						}
					}
				}
			} catch (UnknownHostException e) {
				logger.error("Error checking remote address: {}", e.getMessage());
			}
		} else {
			String clickCloudUpdate = Translator.translate("CheckVersion.clickCloudUpdate", locale);
			behindVersionMsg = """
			                   <a href='https://owlcms-cloud.fly.dev/apps' style='text-decoration:underline'>%s</a>
			                   """
			        .formatted(clickCloudUpdate);
		}

		String aheadVersionMsg = Translator.translate("CheckVersion.ahead", locale);
		String warningUnicode = result.comparison() < 0 ? "\u26A0 " : "";
			
		String formatted = MessageFormat.format(
			        "<div>{6}{1} {0, choice, 0#{2} {3}|1#{4}|2#{2} {5}}</div>",
			        result.comparison() + 1, runningMsg, referenceVersionMsg, behindVersionMsg, okVersionMsg, aheadVersionMsg, warningUnicode);
			
		Html div = new Html(formatted);
		if (result.comparison() < 0) {
			div.getStyle().set("color", "red");
		}
		return div;
	}
	
	private static String mdnsUrl(String hostName) {
		int port = StartupUtils.getServerPort();
		return "http://" + hostName + (port == 80 ? "" : ":" + port);
	}

	/** Puts the announced URL first, removing the same URL when it is already listed. */
	private void showMdnsUrl(String url) {
		this.urlList.getChildren()
		        .filter(item -> item.getChildren().anyMatch(c -> c instanceof Anchor a && url.equals(a.getHref())))
		        .toList()
		        .forEach(this.urlList::remove);
		this.urlList.addComponentAsFirst(new ListItem(new Anchor(url, url)));
	}

	private void logUsage(Locale locale) {
		HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
		VaadinRequest request = VaadinRequest.getCurrent();
		String forwarded = request.getHeader("X-FORWARDED-FOR");
		String ipAddress;
		if (forwarded == null) {
			ipAddress = request.getRemoteAddr();
		} else {
			// original address is first in list, by definition
			String[] path = forwarded.split(", ");
			ipAddress = path[0];
		}

		boolean local = false;
		InetAddress a = null;
		if (InetAddressUtils.isIPv4Address(ipAddress)) {
			try {
				a = InetAddress.getByName(ipAddress);
			} catch (UnknownHostException e) {
				// can't happen, will be a numerical address
			}
		} else {
			try {
				a = InetAddress.getByName(ipAddress);
			} catch (UnknownHostException e) {
				// can't happen, will be a numerical address
			}
		}

		// the origin will be localhost (ipv4 or ipv6) or an ip local address when running locally
		// the remote logger will use the x-forwarded-for header to obtain the public ip address
		if (a != null && (a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress())) {
			local = true;
		}

		// When running in the cloud,the remote logger gets the cloud server as the originating address, which is
		// useless.
		// But owlcms receives the browser address in x-forwarded-for so owlcms injects the browser in the logging data.

		// The default time zone has already been overridden if specified in the database or environment.
		String tzId = TimeZone.getDefault().getID().replaceAll("/", "_");

		String usageStr = "https://usage.jflamy.dev/?"
		        + "&version=" + this.currentVersionString
		        + "&localdate=" + LocalDate.now().toString()
		        + "&localtime=" + LocalTime.now().toString()
		        + "&timezone=" + tzId
		        + "&locale=" + locale
		        + (local ? "" : "&origin=" + ipAddress)
		        + (JPAService.isLocalDb() ? "&local=true" : "&local=false");

		// fire and forget
		new Thread(() -> {
			// try 3 times, increasing timeout by 1 second.
			for (int i = 0; i < 3; i++) {
				try {
					HttpRequest usageRequest = HttpRequest
					        .newBuilder(URI.create(usageStr))
					        .timeout(Duration.ofMillis(2000 + (i * 1000)))
					        .build();
					client.send(usageRequest, BodyHandlers.ofString());
					OwlcmsSession.setAttribute(USAGE_STR, usageStr);
					logger.info("logged usage {}", OwlcmsSession.getAttribute(USAGE_STR));
					break;
				} catch (Throwable e) {
					logger.error("could not log usage - attempt {}: {}", i, e.getMessage());
				}
			}
		}).start();
	}

	private void showReleaseNotice(String kind, String notice) {
		boolean danger = kind.equals("snapshot") || kind.equals("alpha");
		Markdown markdown = new Markdown(notice);
		this.releaseNoticePlaceholder.removeAll();
		this.releaseNoticePlaceholder.add(markdown);
		this.releaseNoticePlaceholder.getStyle()
		        .set("border-left", "6px solid " + (danger ? "#d32f2f" : "#f57c00"))
		        .set("padding", "0 1em")
		        .set("margin-bottom", "1ex");
	}
}