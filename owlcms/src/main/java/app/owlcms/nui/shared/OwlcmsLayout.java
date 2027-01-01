/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.shared;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.slf4j.LoggerFactory;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Direction;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment;
import com.vaadin.flow.component.orderedlayout.FlexLayout;
import com.vaadin.flow.component.orderedlayout.FlexLayout.FlexDirection;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.page.ColorScheme;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.dom.Style;
import com.vaadin.flow.router.AfterNavigationEvent;
import com.vaadin.flow.router.AfterNavigationObserver;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinServletRequest;
import com.vaadin.flow.server.VaadinServletResponse;

import app.owlcms.access.AccessUi;
import app.owlcms.access.AccountModeAuthenticator;
import app.owlcms.access.AccountPasswords;
import app.owlcms.access.Principal;
import app.owlcms.access.SessionLogout;
import app.owlcms.audit.AuthAudit;
import app.owlcms.data.config.Config;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.nui.admin.AdminView;
import app.owlcms.nui.displays.DisplayNavigationContent;
import app.owlcms.nui.home.AccountView;
import app.owlcms.nui.home.HomeNavigationContent;
import app.owlcms.nui.home.InfoNavigationContent;
import app.owlcms.nui.home.navigation.MobileNavigationContent;
import app.owlcms.nui.lifting.LiftingNavigationContent;
import app.owlcms.nui.preparation.PreparationNavigationContent;
import app.owlcms.nui.preparation.PublicRecordsContent;
import app.owlcms.nui.preparation.RecordContent;
import app.owlcms.nui.preparation.RecordsPreparationNavigationContent;
import app.owlcms.nui.results.ResultsNavigationContent;
import ch.qos.logback.classic.Logger;

/**
 * The main view is a top-level placeholder for other views.
 */
@SuppressWarnings({ "serial", "deprecation" })
public class OwlcmsLayout extends AppLayout implements AfterNavigationObserver {

	public static final String LARGE = "text-l";
	public static final String NONE = "m-0";
	/** Key under which the color scheme preference is kept in the browser's local storage. */
	private static final String COLOR_SCHEME_KEY = "owlcms.colorScheme";
	private static final String DARK = "dark";
	private static final String LIGHT = "light";
	Logger logger = (Logger) LoggerFactory.getLogger(OwlcmsLayout.class);
	private Component viewTitle;
	protected List<Component> navBarComponents;
	private DrawerToggle drawerToggle;
	private ComboBox<Locale> localeDropDown;
	private FlexLayout menuArea;
	private HorizontalLayout header;
	private boolean margin;
	private Tabs drawerTabs;
	/** Full-height column holding the tabs, a spacer and the logged-in account at the bottom. */
	private Div drawerContent;
	private HorizontalLayout accountRow;
	private Span accountName;
	private Tab colorSchemeToggle;
	private Tab logoutEntry;
	private boolean accountEntryShown;
	private boolean passwordChangeMenu;
	private Icon colorSchemeIcon;
	private Span colorSchemeLabel;
	private boolean darkMode;
	/** The tab's identity, for the menu access checks. Captured at each navigation: the layout is reused. */
	private Principal principal;
	/** The session login, for the account name, the logout entry and the password change menu. */
	private Principal login;

	public OwlcmsLayout() {
		OwlcmsFactory.waitDBInitialized();
		capturePrincipal();
		this.navBarComponents = new ArrayList<>();
		// create default empty components. Content will fill them in.
		populateHeader();
		// setPrimarySection(Section.DRAWER);
		addDrawerContent();
		setContent(null);
	}

	@Override
	public void addToNavbar(boolean touchOptimized, Component... components) {
		this.navBarComponents.addAll(Arrays.asList(components));
		super.addToNavbar(touchOptimized, components);
	}

	@Override
	public void addToNavbar(Component... components) {
		this.navBarComponents.addAll(Arrays.asList(components));
		super.addToNavbar(components);
	}

	public void closeDrawer() {
		setDrawerOpened(false);
	}

	public DrawerToggle getDrawerToggle() {
		return this.drawerToggle;
	}

	public ComboBox<Locale> getLocaleDropDown() {
		return this.localeDropDown;
	}

	public FlexLayout getMenuArea() {
		return this.menuArea;
	}

	/**
	 * @return the navBarComponents
	 */
	public List<Component> getNavBarComponents() {
		return this.navBarComponents;
	}

	public Component getViewTitle() {
		return this.viewTitle;
	}

	/**
	 * The color scheme preference is kept in the browser, so it can only be read once the UI is
	 * attached, and only asynchronously.
	 */
	@Override
	protected void onAttach(AttachEvent attachEvent) {
		super.onAttach(attachEvent);
		UI ui = attachEvent.getUI();
		ui.getPage()
		        .executeJs("return window.localStorage.getItem($0);", COLOR_SCHEME_KEY)
		        .then(String.class, stored -> applyColorScheme(ui, DARK.equals(stored)));
	}

	@Override
	public void remove(Component... components) {
		for (Component c : components) {
			if (this.navBarComponents.contains(c)) {
				this.navBarComponents.remove(c);
			}
		}
		super.remove(components);
	}

	public void setMenuArea(FlexLayout horizontalLayout) {
		this.menuArea = horizontalLayout;
	}

	public void setMenuTitle(Component topBarTitle) {
		Component curTitle = getViewTitle();
		// curTitle lives inside the header, not in the AppLayout navbar slot, so it must
		// be detached from its actual parent rather than through AppLayout.remove().
		removeFromActualParent(curTitle);
		setViewTitle(topBarTitle);
		updateHeader(this.margin);
	}

	public void setMenuTitle(String topBarTitle) {
		if (getViewTitle() instanceof NativeLabel) {
			((NativeLabel) getViewTitle()).setText(topBarTitle);
		} else {
			setMenuTitle(new NativeLabel(topBarTitle));
		}
	}

	public void setMenuVisible(boolean hamburgerShown) {
		getDrawerToggle().setVisible(hamburgerShown);
	}

	/**
	 * @param navBarComponents the navBarComponents to set
	 */
	public void setNavBarComponents(List<Component> navBarComponents) {
		this.navBarComponents = navBarComponents;
	}

	public void showLocaleDropdown(boolean b) {
		getLocaleDropDown().getStyle().set("display", b ? "flex" : "none");
	}

	@Override
	public void showRouterLayoutContent(HasElement content) {
		if (content instanceof OwlcmsLayoutAware) {
			OwlcmsLayoutAware appContent = (OwlcmsLayoutAware) content;
			appContent.setPadding(false);
			appContent.getStyle().set("padding", "0 1em 0.5em");
			appContent.setRouterLayout(this);
			super.showRouterLayoutContent(content);
			appContent.setHeaderContent();
		} else {
			super.showRouterLayoutContent(content);
			populateHeader();
		}

	}

	public void updateHeader(boolean margin) {
		this.margin = margin;
		this.header.setMargin(margin);
		this.header.setPadding(false);
		// Detach the shared header components from whatever parent currently claims them
		// before re-adding them in canonical order. This keeps both sides of each
		// parent/child link consistent and prevents Vaadin's optimistic removeFromParent()
		// during add() from hitting a parent that no longer lists the child
		// ("Trying to detach an element from parent that does not have it.").
		removeFromActualParent(getDrawerToggle());
		removeFromActualParent(getViewTitle());
		removeFromActualParent(getMenuArea());
		removeFromActualParent(getLocaleDropDown());
		this.header.removeAll();
		this.header.add(getDrawerToggle(), getViewTitle(), getMenuArea(), getLocaleDropDown());
		this.header.setFlexGrow(1.0D, getMenuArea());
		this.header.setWidth("100%");
		this.header.setAlignItems(Alignment.CENTER);
		// keep the language selection pinned to the top even when the menu area wraps
		// onto multiple rows and makes the header taller
		getLocaleDropDown().getStyle().set("align-self", "flex-start");

		clearNavBar();
		addToNavbar(false, this.header);
	}

	@Override
	public void afterNavigation(AfterNavigationEvent event) {
		capturePrincipal();
		refreshDrawerIfNeeded();
		if (Translator.isRTL(OwlcmsSession.getLocale())) {
			UI.getCurrent().setDirection(Direction.RIGHT_TO_LEFT);
		}
		// The visible left label is set per-page by each content's setHeaderContent()
		// (called from showRouterLayoutContent). We must NOT overwrite it here with the
		// @PageTitle annotation value: pages that use HasDynamicTitle (e.g. Home, Announcer)
		// have no @PageTitle, so getCurrentPageTitle() returns "" and would blank the header.
	}

	/**
	 * Create the top bar.
	 *
	 * Note: the top bar is created before the content.
	 *
	 * @see #showRouterLayoutContent(HasElement) for how to content to layout and vice-versa
	 *
	 * @param header
	 */
	protected FlexLayout createMenuArea() {
		FlexLayout hLayout = new FlexLayout();
		hLayout.setFlexDirection(FlexDirection.ROW);
		return hLayout;
	}

	protected void populateHeader() {
		this.header = new HorizontalLayout();
		this.header.setPadding(false);
		this.header.setSpacing(false);

		setDrawerToggle(new DrawerToggle());
		getDrawerToggle().getElement().setAttribute("aria-label", "Menu drawerToggle");
		getDrawerToggle().setSizeUndefined();

		setViewTitle(new NativeLabel());
		Style style = getViewTitle().getElement().getStyle();
		style.set("font-size", "large");
		style.set("padding-right", "1em");

		setMenuArea(createMenuArea());

		setLocaleDropDown(createLocaleDropdown());

		updateHeader(true);
	}

	private void addDrawerContent() {
		Tabs tabs = getTabs();
		this.colorSchemeToggle = createColorSchemeToggle();
		tabs.add(this.colorSchemeToggle);
		this.logoutEntry = createLogoutEntry();
		tabs.add(this.logoutEntry);
		installDrawerTabs(tabs);
	}

	/** Puts the tabs at the top of the drawer, creating the column that also holds the account at the bottom. */
	private void installDrawerTabs(Tabs tabs) {
		if (this.drawerTabs != null) {
			this.drawerTabs.removeFromParent();
		}
		if (this.drawerContent == null) {
			this.drawerContent = createDrawerContent();
			addToDrawer(this.drawerContent);
		}
		this.drawerContent.addComponentAsFirst(tabs);
		this.drawerTabs = tabs;
	}

	private Div createDrawerContent() {
		Icon icon = new Icon(VaadinIcon.USER);
		icon.getStyle().set("flex-shrink", "0").set("width", "var(--lumo-icon-size-s)")
		        .set("height", "var(--lumo-icon-size-s)");
		this.accountName = new Span();
		this.accountName.getStyle().set("overflow", "hidden").set("text-overflow", "ellipsis")
		        .set("white-space", "nowrap");
		this.accountRow = new HorizontalLayout(icon, this.accountName);
		this.accountRow.setAlignItems(Alignment.CENTER);
		this.accountRow.setSpacing(true);
		this.accountRow.getStyle().set("padding", "var(--lumo-space-m)").set("box-sizing", "border-box")
		        .set("color", "var(--lumo-secondary-text-color)").set("font-size", "var(--lumo-font-size-s)");
		this.accountRow.setWidthFull();
		this.accountRow.setVisible(false);

		Div spacer = new Div();
		spacer.getStyle().set("flex-grow", "1");

		Div content = new Div(spacer, this.accountRow);
		content.getStyle().set("display", "flex").set("flex-direction", "column").set("height", "100%")
		        .set("box-sizing", "border-box");
		return content;
	}

	private void capturePrincipal() {
		this.principal = AccessUi.currentPrincipal();
		this.login = OwlcmsSession.getPrincipal();
	}

	/** In accounts mode, shows who is logged in at the bottom of the drawer. */
	private void updateAccountName() {
		if (this.accountRow == null) {
			return;
		}
		Principal principal = this.login;
		boolean shown = Config.getCurrent().isAccountsMode() && principal != null
		        && principal.source() == Principal.AuthSource.ACCOUNT;
		this.accountRow.setVisible(shown);
		if (shown) {
			String platform = principal.loginPlatform() != null ? " (" + principal.loginPlatform() + ")" : "";
			this.accountName.setText(principal.username() + platform);
			this.accountRow.getElement().setAttribute("title", principal.username() + platform);
		}
	}

	/** Account sessions, and PIN sessions that entered a PIN, can log out. */
	private Tab createLogoutEntry() {
		Icon icon = new Icon(VaadinIcon.SIGN_OUT);
		icon.getStyle().set("box-sizing", "border-box")
		        .set("margin-inline-end", "var(--lumo-space-m)")
		        .set("padding", "var(--lumo-space-xs)");

		Anchor entry = new Anchor();
		entry.add(icon, new Span(Translator.translate("Access.Logout")));
		entry.getElement().setAttribute("router-link", true);
		entry.getStyle().set("cursor", "pointer");
		entry.getElement().addEventListener("click", e -> logout());

		Tab tab = new Tab(entry);
		tab.setVisible(false);
		return tab;
	}

	private void updateLogoutEntry() {
		if (this.logoutEntry == null) {
			return;
		}
		Principal principal = this.login;
		Principal.AuthSource source = principal != null ? principal.source() : null;
		boolean accountsMode = Config.getCurrent().isAccountsMode();
		this.logoutEntry.setVisible(accountsMode ? source == Principal.AuthSource.ACCOUNT
		        : source == Principal.AuthSource.OFFICIALS_PIN || source == Principal.AuthSource.DISPLAY_PIN);
	}

	private void logout() {
		UI ui = UI.getCurrent();
		Principal principal = this.login;
		if (principal != null && principal.source() == Principal.AuthSource.ACCOUNT) {
			AccountModeAuthenticator.logout(principal, "user logout");
		} else {
			AuthAudit.loggedOut("PIN", "-", "user logout", null);
			// these live in the HTTP session, which the logout ends along with the remembered browser
			OwlcmsSession.setPrincipal(null);
			OwlcmsSession.setAuthenticated(false);
			OwlcmsSession.setDisplayAuthenticated(false);
		}
		SessionLogout.redirectAllAndInvalidate(ui.getSession(), VaadinServletRequest.getCurrent(),
		        VaadinServletResponse.getCurrent());
	}

	/**
	 * Create the entry at the bottom of the drawer that switches between the light and the dark
	 * color scheme. The entry always offers the scheme that is not currently in use.
	 *
	 * Built like the documentation entry, that is an anchor rather than a router link, because it
	 * is an action and not a destination.
	 */
	private Tab createColorSchemeToggle() {
		this.colorSchemeIcon = new Icon(VaadinIcon.MOON_O);
		this.colorSchemeIcon.getStyle().set("box-sizing", "border-box")
		        .set("margin-inline-end", "var(--lumo-space-m)")
		        .set("padding", "var(--lumo-space-xs)");
		this.colorSchemeLabel = new Span();

		Anchor entry = new Anchor();
		entry.add(this.colorSchemeIcon, this.colorSchemeLabel);
		entry.getElement().setAttribute("router-link", true);
		entry.getStyle().set("cursor", "pointer");
		entry.getElement().addEventListener("click", e -> {
			UI ui = UI.getCurrent();
			applyColorScheme(ui, !this.darkMode);
			ui.getPage().executeJs("window.localStorage.setItem($0, $1);",
			        COLOR_SCHEME_KEY, this.darkMode ? DARK : LIGHT);
		});

		updateColorSchemeToggle();
		return new Tab(entry);
	}

	/**
	 * Apply the color scheme to the given UI and update the drawer entry accordingly.
	 *
	 * @param ui   the UI to act on; passed explicitly because this is also called from a
	 *             JavaScript result callback
	 * @param dark true to use the dark color scheme
	 */
	private void applyColorScheme(UI ui, boolean dark) {
		this.darkMode = dark;
		ui.getPage().setColorScheme(dark ? ColorScheme.Value.DARK : ColorScheme.Value.LIGHT);
		updateColorSchemeToggle();
	}

	private void updateColorSchemeToggle() {
		if (this.colorSchemeIcon == null) {
			return;
		}
		this.colorSchemeIcon.setIcon(this.darkMode ? VaadinIcon.SUN_O : VaadinIcon.MOON_O);
		this.colorSchemeLabel.setText(Translator
		        .translate(this.darkMode ? "ColorScheme.Light" : "ColorScheme.Dark"));
	}

	private void clearNavBar() {
		for (Component c : getNavBarComponents()) {
			try {
				super.remove(c);
			} catch (Exception e) {
				this.logger.error("removing component not present.");
			}
		}
		this.navBarComponents.clear();
	}

	private ComboBox<Locale> createLocaleDropdown() {
		ComboBox<Locale> sessionLocaleField = new ComboBox<>();
		// sessionLocaleField.setWidth("24ch");
		sessionLocaleField.setClearButtonVisible(true);
		// the browser's own language and country come first in their language, so they can be chosen explicitly
		List<Locale> usefulLocales = OwlcmsSession.languageMenuChoices(Translator.getUsefulLocales());
		sessionLocaleField.setItems(new ListDataProvider<>(usefulLocales));
		sessionLocaleField.setItemLabelGenerator((locale) -> locale.getDisplayName(locale));
		sessionLocaleField.setValue(Translator.getLocale());
		sessionLocaleField.addValueChangeListener(e -> {
			OwlcmsSession.getCurrent().setLocale(e.getValue());
			UI.getCurrent().getPage().reload();
		});
		return sessionLocaleField;
	}

	@SuppressWarnings("deprecation")
	private Tab createTab(Icon viewIcon, String viewName, Class<? extends Component> viewClass) {
		viewIcon.getStyle().set("box-sizing", "border-box")
		        .set("margin-inline-end", "var(--lumo-space-m)")
		        .set("padding", "var(--lumo-space-xs)");

		RouterLink link = new RouterLink();
		link.add(viewIcon, new Span(viewName));
		link.setRoute(viewClass);
		link.setTabIndex(-1);

		return new Tab(link);
	}

	private Tab createTab(Icon viewIcon, String viewName,
	        String docOpener) {
		Anchor a = new Anchor();
		a.setHref(docOpener);
		a.setTarget("_blank");
		a.add(viewIcon);
		// copied from router-link
		viewIcon.getElement().setAttribute("style",
		        "padding: var(--lumo-space-xs); margin-inline-end: var(--lumo-space-m); box-sizing: border-box;");
		a.add(new Span(viewName));
		a.getElement().setAttribute("router-link", true);

		return new Tab(a);
	}

	/**
	 * The home page of the built-in tracker. It runs on the same computer as owlcms, so the browser reaches it under the
	 * name it uses for owlcms. It opens in the language of this page.
	 */
	private Tab createPluginsTab(String trackerPage) {
		Tab tab = createTab(new Icon(VaadinIcon.PLUG), Translator.translate("Plugins_Menu"), trackerPage);
		tab.getElement().executeJs("""
		        const link = this.querySelector('a');
		        const page = new URL(link.href);
		        if (['localhost', '127.0.0.1'].includes(page.hostname)) {
		        	page.hostname = window.location.hostname;
		        }
		        page.searchParams.set('lang', $0);
		        link.href = page.href;
		        """, Translator.getLocale().toString());
		return tab;
	}

	private Tabs getTabs() {
		Tabs tabs = new Tabs();
		Principal principal = this.login;
		String docOpener = "https://jflamy.github.io/owlcms4/#/index";
		// every other page redirects to the account page until the password is changed
		this.passwordChangeMenu = AccountPasswords.mustChangePassword(principal);
		if (this.passwordChangeMenu) {
			this.accountEntryShown = true;
			tabs.add(createTab(new Icon(VaadinIcon.USER), Translator.translate("Access.Account"), AccountView.class));
			tabs.setOrientation(Tabs.Orientation.VERTICAL);
			return tabs;
		}
		boolean recordsOnly = Config.getCurrent().isRecordRepository();
		if (recordsOnly) {
			addTabIfAllowed(tabs, new Icon(VaadinIcon.TROPHY), Translator.translate("RecordEvent.PageTitle"),
			        PublicRecordsContent.class);
			addTabIfAllowed(tabs, new Icon(VaadinIcon.DATABASE), Translator.translate("Configuration"),
			        RecordsPreparationNavigationContent.class);
			tabs.setOrientation(Tabs.Orientation.VERTICAL);
			return tabs;
		}
		// boolean tv = new OwlcmsLicense().isFeatureAllowed("tv");
		addTabIfAllowed(tabs, new Icon(VaadinIcon.HOME), Translator.translate("Home"), HomeNavigationContent.class);
		addTabIfAllowed(tabs, new Icon(VaadinIcon.GROUP), Translator.translate("PrepareCompetition"),
		        PreparationNavigationContent.class);
		addTabIfAllowed(tabs, new Icon(VaadinIcon.MICROPHONE), Translator.translate("RunLiftingGroup"),
		        LiftingNavigationContent.class);
		addTabIfAllowed(tabs, new Icon(VaadinIcon.DESKTOP), Translator.translate("StartDisplays"),
		        DisplayNavigationContent.class);
		addTabIfAllowed(tabs, new Icon(VaadinIcon.PRINT), Translator.translate("Results"), ResultsNavigationContent.class);
		addTabIfAllowed(tabs, new Icon(VaadinIcon.TROPHY), Translator.translate("RecordEvent.PageTitle"), RecordContent.class);
		String trackerPage = Config.getBuiltInTrackerPage();
		if (trackerPage != null
		        && AccessUi.canOpen(this.principal, DisplayNavigationContent.class, OwlcmsSession.getFop())) {
			tabs.add(createPluginsTab(trackerPage));
		}
		tabs.add(createTab(new Icon(VaadinIcon.QUESTION_CIRCLE), Translator.translate("Documentation_Menu"), docOpener));
		if (AdminView.isMenuEntryAvailable(this.principal)) {
			tabs.add(createTab(new Icon(VaadinIcon.TOOLS), Translator.translate("Admin.Menu"), AdminView.class));
		}
		this.accountEntryShown = isAccountEntryAvailable(principal);
		if (this.accountEntryShown) {
			tabs.add(createTab(new Icon(VaadinIcon.USER), Translator.translate("Access.Account"), AccountView.class));
		}
		addTabIfAllowed(tabs, new Icon(VaadinIcon.INFO_CIRCLE_O), Translator.translate("About"), InfoNavigationContent.class);
		// last, just above the color scheme entry
		addTabIfAllowed(tabs, new Icon(VaadinIcon.MOBILE), Translator.translate("Mobile"), MobileNavigationContent.class);

		Translator.translate("RunLiftingGroup");
		tabs.setOrientation(Tabs.Orientation.VERTICAL);
		return tabs;
	}

	/** Only a named account has a page of its own; PIN and backdoor sessions do not. */
	private static boolean isAccountEntryAvailable(Principal principal) {
		return Config.getCurrent().isAccountsMode() && principal != null
		        && principal.source() == Principal.AuthSource.ACCOUNT;
	}

	private void addTabIfAllowed(Tabs tabs, Icon icon, String label, Class<? extends Component> viewClass) {
		if (AccessUi.canOpen(this.principal, viewClass, OwlcmsSession.getFop())) {
			tabs.add(createTab(icon, label, viewClass));
		}
	}

	private void setDrawerToggle(DrawerToggle drawerToggle) {
		this.drawerToggle = drawerToggle;
	}

	private void setLocaleDropDown(ComboBox<Locale> localeDropDown) {
		this.localeDropDown = localeDropDown;
	}

	private void setViewTitle(Component topBarTitle) {
		this.viewTitle = topBarTitle;
	}

	/**
	 * Detach a component from its actual current parent, if any.
	 *
	 * Only removes the child when the recorded parent really lists it, so a parent/child link
	 * that is out of sync cannot trigger the "Trying to detach an element from parent that does
	 * not have it." assertion. After this call the component is safe to add to a new parent.
	 *
	 * @param component the component to detach (may be {@code null})
	 */
	private void removeFromActualParent(Component component) {
		if (component == null) {
			return;
		}
		Element element = component.getElement();
		Element parent = element.getParent();
		if (parent != null && parent.getChildren().anyMatch(e -> e.equals(element))) {
			parent.removeChild(element);
		}
	}

	private void refreshDrawerIfNeeded() {
		boolean accountEntryWasShown = this.accountEntryShown;
		boolean passwordChangeMenuWasShown = this.passwordChangeMenu;
		Tabs newTabs = getTabs();
		// the drawer also holds the color scheme and logout entries, which getTabs() does not produce
		int extraEntries = (this.colorSchemeToggle != null ? 1 : 0) + (this.logoutEntry != null ? 1 : 0);
		if (this.drawerTabs != null
		        && (newTabs.getComponentCount() != this.drawerTabs.getComponentCount() - extraEntries
		                || accountEntryWasShown != this.accountEntryShown
		                || passwordChangeMenuWasShown != this.passwordChangeMenu)) {
			this.drawerTabs.removeFromParent();
			// keep the color scheme entry at the bottom of the drawer. It is normally created
			// with the drawer, but an instance that predates a class redefinition will not have
			// one, so create it on demand.
			if (this.colorSchemeToggle == null) {
				this.colorSchemeToggle = createColorSchemeToggle();
			}
			newTabs.add(this.colorSchemeToggle);
			if (this.logoutEntry == null) {
				this.logoutEntry = createLogoutEntry();
			}
			newTabs.add(this.logoutEntry);
			installDrawerTabs(newTabs);
		}
		updateLogoutEntry();
		updateAccountName();
		// select the tab matching the current content's route
		if (this.drawerTabs != null && getContent() != null) {
			Route route = getContent().getClass().getAnnotation(Route.class);
			if (route != null) {
				String routeValue = route.value();
				for (int i = 0; i < this.drawerTabs.getComponentCount(); i++) {
					Tab tab = (Tab) this.drawerTabs.getComponentAt(i);
					tab.getChildren()
					        .filter(c -> c instanceof RouterLink)
					        .map(c -> (RouterLink) c)
					        .findFirst()
					        .ifPresent(link -> {
						        String href = link.getHref();
						        if (href != null && href.equals(routeValue)) {
							        this.drawerTabs.setSelectedTab(tab);
						        }
					        });
				}
			}
		}
	}

}
