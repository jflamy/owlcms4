/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms;

import org.eclipse.jetty.io.EofException;
import org.slf4j.LoggerFactory;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.ColorScheme;
import com.vaadin.flow.component.page.LoadingIndicatorConfiguration;
import com.vaadin.flow.component.page.Push;
import com.vaadin.flow.server.AppShellSettings;
import com.vaadin.flow.server.ErrorEvent;
import com.vaadin.flow.server.ErrorHandler;
import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.UnsupportedBrowserEvent;
import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.VaadinServiceInitListener;
import com.vaadin.flow.server.VaadinServletRequest;
import com.vaadin.flow.server.VaadinServletResponse;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.communication.IndexHtmlRequestListener;
import com.vaadin.flow.server.communication.IndexHtmlResponse;
import com.vaadin.flow.theme.lumo.Lumo;

import app.owlcms.access.AccessControlListener;
import app.owlcms.apputils.NotificationUtils;
import app.owlcms.data.jpa.StaleSingletonException;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.servlet.StopProcessingException;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.StartupUtils;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Use the @PWA annotation make the application installable on phones, tablets and some desktop browsers.
 */
@SuppressWarnings("serial")
// @PWA(name = "Olympic Weightlifting Competition Management System", shortName = "owlcms")
@Push
// Styles are loaded in this order: the Lumo theme, the compact density preset, then the
// application styles from src/main/resources/META-INF/resources/styles.css
@StyleSheet(Lumo.STYLESHEET)
@StyleSheet(Lumo.COMPACT_STYLESHEET)
@StyleSheet("styles.css")
// Initial color scheme, used until the browser-stored preference is read. The user switches
// schemes from the entry at the bottom of the drawer, see OwlcmsLayout.
@ColorScheme(ColorScheme.Value.LIGHT)
public class AppShell implements AppShellConfigurator, VaadinServiceInitListener, IndexHtmlRequestListener {

	/**
	 * @see com.vaadin.flow.component.page.AppShellConfigurator#configurePage(com.vaadin.flow.server.AppShellSettings)
	 */
	@Override
	public void configurePage(AppShellSettings settings) {
		OwlcmsFactory.waitDBInitialized();
		HttpServletResponse response = VaadinServletResponse.getCurrent().getHttpServletResponse();
		response.addHeader("Content-Language", getCurrentUserLanguage());
		// not a recommended practice
		// settings.addInlineWithContents("<meta http-equiv='content-language'
		// content='"+getCurrentUserLanguage()+"'>", null);
		settings.addLink("shortcut icon", "icons/owlcms.ico");
		settings.addFavIcon("icon", "icons/owlcms.png", "96x96");
		String autoVersion = StartupUtils.getAutoVersion();
		String bigTitleCss = autoVersion.isEmpty()
		        ? "local/fonts/bigtitle.css?v=" + System.currentTimeMillis()
		        : "local/fonts/bigtitle" + autoVersion + ".css";
		settings.addLink("stylesheet", bigTitleCss);
	}

	/**
	 * @see com.vaadin.flow.server.communication.IndexHtmlRequestListener#modifyIndexHtmlResponse(com.vaadin.flow.server.communication.IndexHtmlResponse)
	 */
	@Override
	public void modifyIndexHtmlResponse(IndexHtmlResponse indexHtmlResponse) {
		//System.err.println("//logger.debug( getCurrentUserLanguage "+getCurrentUserLanguage());
		indexHtmlResponse.getDocument().getElementsByTag("html").attr("lang", getCurrentUserLanguage());
	}

	/**
	 * @see com.vaadin.flow.server.VaadinServiceInitListener#serviceInit(com.vaadin.flow.server.ServiceInitEvent)
	 */
	@Override
	public void serviceInit(ServiceInitEvent serviceInitEvent) {
		serviceInitEvent.getSource().addUIInitListener(uiInitEvent -> {
			LoadingIndicatorConfiguration conf = uiInitEvent.getUI().getLoadingIndicatorConfiguration();

			// disable default theme on loading indicator -> loading indicator isn't shown
			// conf.setApplyDefaultTheme(false);

			/*
			 * Delay for showing the indicator and setting the 'first' class name.
			 */
			conf.setFirstDelay(2000); // 300ms is the default

			/* Delay for setting the 'second' class name */
			conf.setSecondDelay(3500); // 1500ms is the default

			/* Delay for setting the 'third' class name */
			conf.setThirdDelay(5000); // 5000ms is the default

			// the page language, decided before the page is built and before access checks show any message
			uiInitEvent.getUI().addBeforeEnterListener(e -> e.getUI().setLocale(OwlcmsSession.resolvePageLocale()));
			// deny-by-default check, runs before any page-level observer
			uiInitEvent.getUI().addBeforeEnterListener(new AccessControlListener());
		});
		serviceInitEvent.addIndexHtmlRequestListener(this);

		// The Referer tells whether Vaadin's browser check redirected from a page, or the configured URL already
		// asked for the refusal page.
		serviceInitEvent.getSource().getEventBus().addListener(UnsupportedBrowserEvent.class, e -> {
			VaadinRequest request = e.getRequest();
			LoggerFactory.getLogger(AppShell.class)./**/warn(
			        "browser refused as too old: client={} url={} referer={} user-agent={}",
			        request.getRemoteAddr(), requestUrl(request), request.getHeader("Referer"),
			        request.getHeader("User-Agent"));
		});

		serviceInitEvent.getSource().addSessionInitListener(sessionInitEvent -> {
			VaadinSession session = sessionInitEvent.getSession();
			ErrorHandler handler = new ErrorHandler() {
				@Override
				public void error(ErrorEvent errorEvent) {
					Throwable t = errorEvent.getThrowable();
					StaleSingletonException stale = StaleSingletonException.find(t);
					if (stale != null) {
						// expected use, not a fault: no stack trace, nothing about the stored values
						LoggerFactory.getLogger("app.owlcms.errorHandler").info("save refused: {}", stale.getMessage());
						if (UI.getCurrent() != null) {
							NotificationUtils.staleSettings(stale.getSavedBy());
						}
						return;
					}
					if (!(t instanceof StopProcessingException) && !(t instanceof EofException)) {
						LoggerFactory.getLogger("app.owlcms.errorHandler").warn("{}\n{}", t.toString(),
						        LoggerUtils.stackTrace(t));
					}
				}
			};
			session.setErrorHandler(handler);
		});

		serviceInitEvent.getSource().addSessionDestroyListener(sde -> {
			// Clear any thread-local copy when the Vaadin session is destroyed to avoid leaks
			try {
				app.owlcms.init.OwlcmsSessionThreadLocal.remove();
			} catch (Throwable t) {
				// ignore
			}
		});
	}

	private String getCurrentUserLanguage() {
		return OwlcmsSession.resolvePageLocale().toString().replace("_", "-");
	}

	private static String requestUrl(VaadinRequest request) {
		if (request instanceof VaadinServletRequest servletRequest) {
			String query = servletRequest.getQueryString();
			return servletRequest.getRequestURL() + (query != null ? "?" + query : "");
		}
		return request.getPathInfo();
	}
}
