/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.nui.home;

import java.util.Map;

import org.slf4j.LoggerFactory;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment;
import com.vaadin.flow.component.orderedlayout.FlexLayout;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.Autocomplete;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Location;
import com.vaadin.flow.router.QueryParameters;
import app.owlcms.access.AccountAuthenticator;
import app.owlcms.access.AccountPasswords;
import app.owlcms.access.AccountLandingPolicy;
import app.owlcms.access.AccessPolicy;
import app.owlcms.access.LoginThrottle;
import app.owlcms.access.PageRule;
import app.owlcms.access.PinModeAuthenticator;
import app.owlcms.access.Principal;
import app.owlcms.access.PublicPage;
import app.owlcms.access.RememberCookies;
import app.owlcms.access.RememberedAccount;
import app.owlcms.access.RememberedBrowser;
import app.owlcms.access.RememberedLogins;
import app.owlcms.access.SameMachineProof;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.VaadinService;
import com.vaadin.flow.server.VaadinServletRequest;
import com.vaadin.flow.server.VaadinServletResponse;

import app.owlcms.apputils.AccessUtils;
import app.owlcms.apputils.AccessUtils.PinCheck;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.audit.AuthAudit;
import app.owlcms.components.fields.OwlcmsPasswordField;
import app.owlcms.data.account.UserAccount;
import app.owlcms.data.account.UserAccountRepository;
import app.owlcms.data.config.Config;
import app.owlcms.data.platform.PlatformRepository;
import app.owlcms.i18n.Translator;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.fieldofplay.FieldOfPlay;
import app.owlcms.nui.preparation.RecordContent;
import app.owlcms.nui.home.navigation.JuryNavigationContent;
import app.owlcms.nui.home.navigation.RefereeNavigationContent;
import app.owlcms.nui.lifting.PassiveAnnouncerContent;
import app.owlcms.nui.lifting.AnnouncerContent;
import app.owlcms.nui.lifting.CompetitionDirectorContent;
import app.owlcms.nui.lifting.LiftingNavigationContent;
import app.owlcms.nui.lifting.WeighinContent;
import app.owlcms.nui.referee.JuryKeypadContent;
import app.owlcms.nui.lifting.MarshallContent;
import app.owlcms.nui.lifting.TCContent;
import app.owlcms.nui.lifting.TimekeeperContent;
import app.owlcms.nui.preparation.PreparationNavigationContent;
import app.owlcms.nui.preparation.RegistrationContent;
import app.owlcms.nui.results.ResultsNavigationContent;
import app.owlcms.nui.displays.DisplayNavigationContent;
import app.owlcms.nui.shared.ContentWrapping;
import app.owlcms.nui.shared.OwlcmsLayout;
import app.owlcms.nui.shared.OwlcmsLayoutAware;
import ch.qos.logback.classic.Logger;

/**
 * Check for proper credentials.
 *
 * Scenarios:
 * <ul>
 * <li>If the IP environment variable is present, it is expected to be a commma-separated address list of IPv4 addresses. Browser must come from one of these
 * addresses The IP address(es) will normally be those for the local router or routers used at the competition site.
 * <li>if a PIN environment variable is present, the PIN will be required (even if no IP whitelist)
 * <li>if PIN enviroment variable is not present, all accesses from the whitelisted routers will be allowed. This can be sufficient if the router password is
 * well-protected (which is not likely). Users can type any NIP, including an empty value.
 * <li>if neither IP nor PIN is present, no check is done (the login view is not displayed).
 * </ul>
 */
@SuppressWarnings("serial")
@PublicPage
@Route(value = LoginView.LOGIN, layout = OwlcmsLayout.class)
public class LoginView extends Composite<VerticalLayout>
        implements OwlcmsLayoutAware, ContentWrapping, HasDynamicTitle {

	public static final String LOGIN = "login";
	static Logger logger = (Logger) LoggerFactory.getLogger(LoginView.class);
	private PasswordField pinField = new OwlcmsPasswordField();
	private Checkbox rememberBrowser = new Checkbox();
	/** Read when the page opens, from the HTTP request that carries the cookies. */
	private boolean remembered;
	private TextField usernameField = new TextField();
	private PasswordField passwordField = new OwlcmsPasswordField();
	/** Accounts mode, when the Administration page allows it: keep the login on this browser until midnight. */
	private Checkbox keepLoggedIn = new Checkbox();
	private Span errorMessage = new Span();
	private OwlcmsLayout routerLayout;

	public LoginView() {
		if (Config.getCurrent().isAccountsMode()) {
			buildAccountsForm();
		} else {
			buildPinForm();
		}
	}

	private H3 createTitle() {
		// brute-force the color because some display views use a white text color.
		H3 h3 = new H3(Translator.translate("Log_In"));
		h3.getStyle().set("color", "var(--lumo-header-text-color)");
		h3.getStyle().set("font-size", "var(--lumo-font-size-xl)");
		return h3;
	}

	private void buildPinForm() {
		this.pinField.setClearButtonVisible(true);
		this.pinField.setRevealButtonVisible(true);
		this.pinField.setAutofocus(true);
		this.pinField.setLabel(Translator.translate("EnterPin"));
		this.pinField.setWidthFull();
		// submitted by the button or Enter only, so that clicking "remember this browser" does not submit
		this.pinField.setValueChangeMode(ValueChangeMode.EAGER);

		H3 h3 = createTitle();
		boolean rememberAllowed = Config.getCurrent().allowsRememberedLogins();

		Button button = new Button(Translator.translate("Login"), e -> submitPin());
		button.addClickShortcut(Key.ENTER);
		button.setWidth("10em");
		button.getThemeNames().add("primary");
		button.getThemeNames().add("icon");

		this.remembered = rememberAllowed && PinModeAuthenticator.isRemembered(rememberKind());
		String rememberLabel = RememberedLogins.PIN_DAYS <= 1 ? "Access.Login.KeepLoggedIn"
		        : "Access.Login.RememberBrowser";
		this.rememberBrowser.setLabel(Translator.translate(rememberLabel));
		this.rememberBrowser.setValue(rememberAllowed && (this.remembered || rememberByDefault()));
		this.rememberBrowser.setVisible(rememberAllowed);
		// unchecking forgets the browser at once: removing access needs no PIN
		this.rememberBrowser.addValueChangeListener(e -> {
			if (e.isFromClient() && !e.getValue() && this.remembered) {
				forgetThisBrowser();
				this.remembered = false;
			}
		});

		VerticalLayout form = new VerticalLayout();
		form.add(h3, this.pinField, this.rememberBrowser, button);
		form.setWidth("20em");
		form.setAlignSelf(Alignment.CENTER, button);

		getContent().add(form);
	}

	private void submitPin() {
		String pin = this.pinField.getValue();
		if ((pin == null || pin.isBlank()) && this.remembered && this.rememberBrowser.getValue()) {
			Principal principal = PinModeAuthenticator.loginRemembered(rememberKind());
			if (principal != null) {
				redirect();
				return;
			}
		}
		PinCheck check = checkPin(pin);
		if (check.blockedSeconds() > 0) {
			this.pinField.setErrorMessage(
			        Translator.translate("Access.TooManyAttempts") + " (" + check.blockedSeconds() + " s)");
			this.pinField.setInvalid(true);
		} else if (!check.accepted()) {
			AuthAudit.loginFailed("PIN", "-", loginKind());
			this.pinField.setErrorMessage(Translator.translate("LoginDenied"));
			this.pinField.setInvalid(true);
		} else {
			Principal principal = authenticatedPrincipal();
			AuthAudit.loginSucceeded("PIN", "-", check.controlPanelToken() ? "control-panel-token" : loginKind(),
			        loginAuditPlatforms(principal));
			this.pinField.setInvalid(false);
			if (check.controlPanelToken()) {
				showPinTokenNotice();
			} else if (this.rememberBrowser.getValue()) {
				rememberThisBrowser();
			}
			redirect();
		}
	}

	private void buildAccountsForm() {
		this.usernameField.setLabel(Translator.translate("Access.Username"));
		this.usernameField.setAutocomplete(Autocomplete.USERNAME);
		this.usernameField.setAutofocus(true);
		this.usernameField.setWidthFull();
		// the built-in administrator is never remembered, including while its role grants are being repaired
		this.usernameField.setValueChangeMode(ValueChangeMode.EAGER);
		this.usernameField.addValueChangeListener(event -> {
			boolean admin = UserAccount.BUILT_IN_ADMIN
			        .equals(UserAccount.normalizeUsername(event.getValue()));
			this.keepLoggedIn.setVisible(!admin);
			if (admin) {
				this.keepLoggedIn.clear();
			}
		});

		this.passwordField.setLabel(Translator.translate("Access.Password"));
		this.passwordField.setAutocomplete(Autocomplete.CURRENT_PASSWORD);
		this.passwordField.setRevealButtonVisible(true);
		this.passwordField.setWidthFull();

		this.errorMessage.getStyle().set("color", "var(--lumo-error-text-color)");
		this.errorMessage.setVisible(false);

		Button button = new Button(Translator.translate("Login"), e -> submitAccount());
		button.addClickShortcut(Key.ENTER);
		button.setWidth("10em");
		button.getThemeNames().add("primary");
		button.getThemeNames().add("icon");

		VerticalLayout form = new VerticalLayout();
		form.add(createTitle());
		if (!UserAccountRepository.adminHasPassword()) {
			Paragraph notice = new Paragraph(Translator.translate("Access.Login.UseControlPanelToken"));
			notice.getStyle().set("font-size", "var(--lumo-font-size-s)");
			notice.getStyle().set("color", "var(--lumo-secondary-text-color)");
			form.add(notice);
		}
		form.add(this.usernameField, this.passwordField);
		if (Config.getCurrent().allowsRememberedLogins()) {
			this.keepLoggedIn.setLabel(Translator.translate("Access.Login.KeepLoggedIn"));
			form.add(this.keepLoggedIn);
		}
		form.add(this.errorMessage, button);
		form.setWidth("20em");
		form.setAlignSelf(Alignment.CENTER, button);
		getContent().add(form);
	}

	// runs on the request thread: session rotation needs the current request. Deliberate, bounded CPU cost.
	private void submitAccount() {
		String username = this.usernameField.getValue();
		String clientIp = AccessUtils.getClientIp();
		AccountAuthenticator authenticator = new AccountAuthenticator(UserAccountRepository::findByUsername,
		        LoginThrottle.shared(), SameMachineProof::configuredToken);
		String password = this.passwordField.getValue();
		AccountAuthenticator.Result result = authenticator.authenticate(username, password, clientIp);
		this.passwordField.clear();

		switch (result) {
			case AccountAuthenticator.Result.Success success -> {
				AccountPasswords.upgradeHash(success.account(), password, AuditOrigin.fromUi("Login page"));
				completeAccountAuthentication(success.account(), clientIp, "password");
			}
			case AccountAuthenticator.Result.ControlPanelToken token -> {
				UserAccount admin = AccountPasswords.controlPanelTokenLogin(token.account(),
				        SameMachineProof.configuredToken(), AuditOrigin.fromUi("Login page"));
				completeAccountAuthentication(admin, clientIp, "control-panel-token");
			}
			case AccountAuthenticator.Result.Throttled throttled ->
			    showError(Translator.translate("Access.TooManyAttempts") + " (" + throttled.seconds() + " s)");
			case AccountAuthenticator.Result.Failure _ -> {
				AuthAudit.loginFailed("ACCOUNTS", username, "invalid credentials");
				showError(Translator.translate("Access.LoginFailed"));
			}
		}
	}

	private void completeAccountAuthentication(UserAccount account, String clientIp, String how) {
		VaadinServletRequest request = VaadinServletRequest.getCurrent();
		if (request != null) {
			// new session id on login, against session fixation
			request.changeSessionId();
		}
		Principal principal = Principal.of(account, null);
		if (!AccessPolicy.requiresPlatformChoice(principal)) {
			completeAccountLogin(account, null, clientIp, how);
			return;
		}

		java.util.List<FieldOfPlay> choices = AccessPolicy.loginPlatformChoices(principal,
		        OwlcmsFactory.getFOPs().stream().map(FieldOfPlay::getName).toList()).stream()
		        .map(OwlcmsFactory::getFOPByName).filter(java.util.Objects::nonNull).toList();
		if (choices.isEmpty()) {
			showError(Translator.translate("Access.Denied.Message"));
			return;
		}
		FieldOfPlay requested = requestedLoginPlatform(choices);
		if (choices.size() == 1) {
			completeAccountLogin(account, choices.get(0), clientIp, how);
			return;
		}
		showPlatformChoice(account, clientIp, choices, requested, how);
	}

	private void showPlatformChoice(UserAccount account, String clientIp, java.util.List<FieldOfPlay> choices,
	        FieldOfPlay requested, String how) {
		ComboBox<FieldOfPlay> platformField = new ComboBox<>(Translator.translate("CompetitionPlatform"));
		platformField.setItems(choices);
		platformField.setItemLabelGenerator(FieldOfPlay::getName);
		platformField.setPlaceholder(Translator.translate("SelectPlatform"));
		platformField.setWidthFull();
		platformField.setValue(requested);

		Button button = new Button(Translator.translate("Login"), event -> {
			FieldOfPlay selected = platformField.getValue();
			if (selected == null) {
				showError(Translator.translate("Access.Denied.Message"));
				return;
			}
			completeAccountLogin(account, selected, clientIp, how);
		});
		button.addClickShortcut(Key.ENTER);
		button.setWidth("10em");
		button.getThemeNames().add("primary");
		button.getThemeNames().add("icon");

		VerticalLayout form = new VerticalLayout();
		form.add(createTitle(), platformField, this.errorMessage, button);
		form.setWidth("20em");
		form.setAlignSelf(Alignment.CENTER, button);
		getContent().removeAll();
		getContent().add(form);
	}

	private FieldOfPlay requestedLoginPlatform(java.util.List<FieldOfPlay> choices) {
		com.vaadin.flow.router.QueryParameters queryParameters = OwlcmsSession.getRequestedQueryParameters();
		if (queryParameters == null) {
			return null;
		}
		return queryParameters.getSingleParameter("fop").map(OwlcmsFactory::getFOPByName)
		        .filter(choices::contains).orElse(null);
	}

	private void completeAccountLogin(UserAccount account, FieldOfPlay loginPlatform, String clientIp, String how) {
		Principal principal = Principal.of(account, loginPlatform != null ? loginPlatform.getName() : null);
		OwlcmsSession.setPrincipal(principal);
		if (loginPlatform != null) {
			OwlcmsSession.setFop(loginPlatform);
		}
		logger.info("login user={} ip={} how={}", account.getUsername(), clientIp, how);
		AuthAudit.loginSucceeded("ACCOUNTS", account.getUsername(), how, loginAuditPlatforms(principal));
		// a password login only: never the control panel token, never an administrator
		if ("password".equals(how) && this.keepLoggedIn.getValue()
		        && Config.getCurrent().allowsRememberedLogins() && RememberedAccount.isRememberable(account)) {
			VaadinServletRequest request = VaadinServletRequest.getCurrent();
			VaadinServletResponse response = VaadinServletResponse.getCurrent();
			if (request != null && response != null) {
				RememberCookies.rememberAccount(account, principal.loginPlatform(), request, response, clientIp);
			}
		}
		redirect();
	}

	private static java.util.List<String> loginAuditPlatforms(Principal principal) {
		java.util.List<String> platforms = PlatformRepository.findAll().stream().map(p -> p.getName()).toList();
		return AccessPolicy.platformsWithAccess(principal, platforms);
	}

	protected Principal authenticatedPrincipal() {
		return Principal.admin(Principal.AuthSource.OFFICIALS_PIN);
	}

	private void showError(String message) {
		this.errorMessage.setText(message);
		this.errorMessage.setVisible(true);
	}

	/** What was checked, for the audit trail. */
	protected String loginKind() {
		return "officials pin";
	}

	@Override
	public FlexLayout createMenuArea() {
		return new FlexLayout();
	}

	public String getMenuTitle() {
		return Translator.translate("OWLCMS_Top");
	}

	@Override
	public String getPageTitle() {
		return Translator.translate("Login");
	}

	@Override
	public OwlcmsLayout getRouterLayout() {
		return this.routerLayout;
	}

	@Override
	public void setHeaderContent() {
		NativeLabel label = new NativeLabel(getMenuTitle());
		label.getStyle().set("font-size", "var(--lumo-font-size-xl)");
		Image image = new Image("icons/owlcms.png", "owlcms icon");
		image.getStyle().set("height", "7ex");
		image.getStyle().set("width", "auto");
		HorizontalLayout topBarTitle = new HorizontalLayout(image, label);
		topBarTitle.setAlignSelf(Alignment.CENTER, label);
		this.routerLayout.setMenuTitle(topBarTitle);
		this.routerLayout.setMenuArea(createMenuArea());
		this.routerLayout.showLocaleDropdown(true);
		this.routerLayout.setDrawerOpened(true);
		this.routerLayout.updateHeader(true);
	}

	@Override
	public void setPadding(boolean b) {
		// not needed
	}

	@Override
	public void setRouterLayout(OwlcmsLayout routerLayout) {
		this.routerLayout = routerLayout;
	}

	protected PinCheck checkPin(String value) {
		return AccessUtils.checkOfficialsPin(value);
	}

	/** Which PIN this page checks, for "remember this browser". */
	protected RememberedBrowser.Kind rememberKind() {
		return RememberedBrowser.Kind.OFFICIALS;
	}

	/** Officials often use shared laptops: not remembered unless asked. */
	protected boolean rememberByDefault() {
		return false;
	}

	/** The box was unchecked on a remembered browser: the browser forgets this PIN, on this click's response. */
	private void forgetThisBrowser() {
		VaadinServletRequest request = VaadinServletRequest.getCurrent();
		VaadinServletResponse response = VaadinServletResponse.getCurrent();
		if (request != null && response != null) {
			RememberCookies.forget(rememberKind(), request, response, AccessUtils.getClientIp());
		}
	}

	/** After a correct PIN: the response to the Login click sets the cookie. */
	private void rememberThisBrowser() {
		VaadinServletRequest request = VaadinServletRequest.getCurrent();
		VaadinServletResponse response = VaadinServletResponse.getCurrent();
		if (request != null && response != null) {
			RememberCookies.rememberPin(rememberKind(), request, response, AccessUtils.getClientIp());
		}
	}

	/** After a login with the control panel token: where to set a new officials PIN. */
	private static void showPinTokenNotice() {
		Notification notification = new Notification(Translator.translate("Access.Login.PinTokenNotice",
		        Translator.translate("Admin.Title"), Translator.translate("Admin.SecurityAndAudit")));
		notification.setDuration(15000);
		notification.setPosition(Notification.Position.TOP_CENTER);
		notification.open();
	}

	protected void redirect() {
		String requestedUrl = OwlcmsSession.getRequestedUrl();
		Principal principal = OwlcmsSession.getPrincipal();
		if (Config.getCurrent().isAccountsMode() && principal != null) {
			if (requestedUrl != null && requestedRouteAllowed(principal)) {
				UI.getCurrent().navigate(requestedUrl, OwlcmsSession.getRequestedQueryParameters());
				return;
			}
			redirectAccountLanding(principal);
			return;
		}
		if (requestedUrl != null) {
			UI.getCurrent().navigate(requestedUrl, OwlcmsSession.getRequestedQueryParameters());
		} else if (Config.getCurrent().isRecordRepository()) {
			// same landing page as an authenticated visit to a records-only display or the public records page
			UI.getCurrent().navigate(RecordContent.class);
		} else {
			UI.getCurrent().navigate(HomeNavigationContent.class);
		}
	}

	private boolean requestedRouteAllowed(Principal principal) {
		String path = OwlcmsSession.getRequestedUrl();
		QueryParameters parameters = OwlcmsSession.getRequestedQueryParameters();
		if (path == null || parameters == null) {
			return false;
		}
		Class<?> target = VaadinService.getCurrent().getRouter().resolveNavigationTarget(new Location(path, parameters))
		        .map(state -> state.getNavigationTarget()).orElse(null);
		if (target == null) {
			return false;
		}
		String platform = parameters.getSingleParameter("fop").orElse(principal.loginPlatform());
		return AccessPolicy.canOpen(principal, PageRule.of(target), platform);
	}

	private void redirectAccountLanding(Principal principal) {
		AccountLandingPolicy.singleWorkPage(principal).ifPresentOrElse(page -> {
			QueryParameters parameters = principal.loginPlatform() != null
			        ? QueryParameters.simple(Map.of("fop", principal.loginPlatform())) : QueryParameters.empty();
			switch (page) {
				case HOME -> UI.getCurrent().navigate(HomeNavigationContent.class);
				case COMPETITION_SUPERVISOR -> UI.getCurrent().navigate(CompetitionDirectorContent.class, parameters);
				case PREPARATION -> UI.getCurrent().navigate(PreparationNavigationContent.class, parameters);
				case REGISTRATION -> UI.getCurrent().navigate(RegistrationContent.class, parameters);
				case WEIGHIN -> UI.getCurrent().navigate(WeighinContent.class, parameters);
				case RESULTS -> UI.getCurrent().navigate(ResultsNavigationContent.class, parameters);
				case LIFTING -> UI.getCurrent().navigate(LiftingNavigationContent.class, parameters);
				case ANNOUNCER -> UI.getCurrent().navigate(AnnouncerContent.class, parameters);
				case SPEAKER -> UI.getCurrent().navigate(PassiveAnnouncerContent.class, parameters);
				case MARSHAL -> UI.getCurrent().navigate(MarshallContent.class, parameters);
				case TIMEKEEPER -> UI.getCurrent().navigate(TimekeeperContent.class, parameters);
				case TC -> UI.getCurrent().navigate(TCContent.class, parameters);
				case JURY_CONTROL -> UI.getCurrent().navigate(JuryKeypadContent.class, parameters);
				case REFEREE_NAVIGATION -> UI.getCurrent().navigate(RefereeNavigationContent.class, parameters);
				case JURY_NAVIGATION -> UI.getCurrent().navigate(JuryNavigationContent.class, parameters);
				case DISPLAY_NAVIGATION -> UI.getCurrent().navigate(DisplayNavigationContent.class, parameters);
			}
		}, () -> UI.getCurrent().navigate(HomeNavigationContent.class));
	}

}