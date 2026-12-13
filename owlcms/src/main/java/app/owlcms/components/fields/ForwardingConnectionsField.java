package app.owlcms.components.fields;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.customfield.CustomField;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;

import app.owlcms.data.config.ForwardingConnection;
import app.owlcms.i18n.Translator;
import app.owlcms.monitors.ForwardingEndpointResolver;

@SuppressWarnings("serial")
public class ForwardingConnectionsField extends CustomField<List<ForwardingConnection>> {

	private record RowBinding(ForwardingConnection connection, TextField urlField, Checkbox activeCheckbox) {
	}

	private final VerticalLayout connectionRows = new VerticalLayout();
	private final Button addConnection;
	private final AtomicLong duplicateCheckGeneration = new AtomicLong();
	private final List<RowBinding> rowBindings = new ArrayList<>();
	private final Map<ForwardingConnection, String> duplicateReasons = new IdentityHashMap<>();
	private List<ForwardingConnection> connections = new ArrayList<>();

	/** Blank URLs are dropped on save; only non-blank URLs must carry a supported protocol. */
	public static boolean isValidUrl(String url) {
		return url == null || url.isBlank() || url.trim().matches("^(https?://|wss?://).+");
	}

	public ForwardingConnectionsField() {
		super(new ArrayList<>());
		setWidthFull();

		connectionRows.setPadding(false);
		connectionRows.setSpacing(false);
		connectionRows.setWidthFull();

		addConnection = new Button(Translator.translate("Config.AddEventForwardingConnection"),
		        new Icon(VaadinIcon.PLUS));
		addConnection.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
		addConnection.addClickListener(event -> {
			connections.add(new ForwardingConnection());
			rebuildRows();
			updateValue();
		});

		add(connectionRows, addConnection);
	}

	@Override
	protected void onAttach(AttachEvent attachEvent) {
		super.onAttach(attachEvent);
		scheduleDuplicateCheck();
	}

	@Override
	public void setReadOnly(boolean readOnly) {
		getElement().setProperty("readonly", readOnly);
		addConnection.setEnabled(!readOnly && isEnabled());
		rebuildRows();
	}

	@Override
	public void onEnabledStateChanged(boolean enabled) {
		super.onEnabledStateChanged(enabled);
		addConnection.setEnabled(enabled && !isReadOnly());
		rebuildRows();
	}

	@Override
	protected List<ForwardingConnection> generateModelValue() {
		return connections.stream().map(ForwardingConnection::new).toList();
	}

	@Override
	protected void setPresentationValue(List<ForwardingConnection> newConnections) {
		duplicateReasons.clear();
		connections = newConnections == null
		        ? new ArrayList<>()
		        : newConnections.stream().map(ForwardingConnection::new)
		                .collect(Collectors.toCollection(ArrayList::new));
		rebuildRows();
		scheduleDuplicateCheck();
	}

	private void rebuildRows() {
		connectionRows.removeAll();
		rowBindings.clear();
		for (ForwardingConnection connection : connections) {
			connectionRows.add(createConnectionRow(connection));
		}
	}

	private FlexLayout createConnectionRow(ForwardingConnection connection) {
		boolean managed = connection.isManaged();
		boolean formReadOnly = isReadOnly();
		String duplicateOf = duplicateReasons.get(connection);

		TextField url = new TextField(Translator.translate("Config.EventForwardingURL"));
		OwlcmsPasswordField.disablePasswordManager(url);
		url.setManualValidation(true);
		url.setErrorMessage(Translator.translate("URL.missingProtocol"));
		url.setValue(connection.getUrl() != null ? connection.getUrl() : "");
		url.setInvalid(!isValidUrl(url.getValue()));
		url.setReadOnly(formReadOnly || managed);
		url.setValueChangeMode(ValueChangeMode.LAZY);
		url.setValueChangeTimeout(600);
		url.setMinWidth("18em");
		url.getStyle().set("flex", "1 1 24em");
		applyUrlHelper(url, duplicateOf, Translator.getLocale());

		TextField updateKey = new MaskedSecretField(Translator.translate("Config.UpdateKey"));
		updateKey.setValue(connection.getUpdateKey() != null ? connection.getUpdateKey() : "");
		updateKey.setReadOnly(formReadOnly || managed);
		updateKey.setMinWidth("14em");
		updateKey.getStyle().set("flex", "1 1 18em");
		if (!managed) {
			updateKey.addValueChangeListener(event -> {
				connection.setUpdateKey(event.getValue());
				updateValue();
			});
		}

		boolean shadowedByDuplicate = duplicateOf != null;
		Checkbox active = new Checkbox(Translator.translate("Active"),
		        !shadowedByDuplicate && connection.isActive());
		active.setReadOnly(formReadOnly || shadowedByDuplicate);
		active.getStyle().set("align-self", "center");

		if (!managed) {
			url.addValueChangeListener(event -> {
				connection.setUrl(event.getValue());
				url.setInvalid(!isValidUrl(event.getValue()));
				updateValue();
				scheduleDuplicateCheck();
			});
		}

		active.addValueChangeListener(event -> {
			if (!event.isFromClient()) {
				return;
			}
			connection.setActive(event.getValue());
			updateValue();
			scheduleDuplicateCheck();
		});

		Button remove = new Button(Translator.translate("Delete"), new Icon(VaadinIcon.TRASH));
		remove.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_PRIMARY);
		remove.setAriaLabel(Translator.translate("Config.RemoveEventForwardingConnection"));
		remove.setEnabled(!formReadOnly);
		remove.getStyle().set("align-self", "center");
		remove.addClickListener(event -> {
			connections.remove(connection);
			duplicateReasons.remove(connection);
			rebuildRows();
			updateValue();
			scheduleDuplicateCheck();
		});

		FlexLayout row = new FlexLayout(url, updateKey, active);
		if (managed) {
			String badgeKey = connection.isControlPanelManaged()
			        ? "Config.ControlPanelManaged"
			        : "Config.EnvironmentManaged";
			Span badge = new Span(Translator.translate(badgeKey));
			badge.getElement().setAttribute("theme", "badge primary");
			badge.getStyle().set("align-self", "center");
			row.add(badge);
		} else {
			row.add(remove);
		}
		row.setWidthFull();
		row.getStyle().set("flex-wrap", "wrap");
		row.getStyle().set("gap", "var(--lumo-space-m)");
		row.getStyle().set("padding-bottom", "var(--lumo-space-s)");

		rowBindings.add(new RowBinding(connection, url, active));
		return row;
	}

	private void scheduleDuplicateCheck() {
		UI ui = getUI().orElse(null);
		if (ui == null) {
			return;
		}
		long generation = duplicateCheckGeneration.incrementAndGet();
		Locale capturedLocale = Translator.getLocale();
		List<ForwardingConnection> snapshot = connections.stream().map(ForwardingConnection::new).toList();

		CompletableFuture.supplyAsync(() -> ForwardingEndpointResolver.findDuplicateActiveIndices(snapshot))
		        .thenAccept(duplicates -> ui.access(() -> {
			        if (!isAttached() || duplicateCheckGeneration.get() != generation) {
				        return;
			        }
			        boolean formReadOnly = isReadOnly();
			        duplicateReasons.clear();
			        for (int i = 0; i < rowBindings.size(); i++) {
				        RowBinding binding = rowBindings.get(i);
				        String duplicateOf = duplicates.get(i);
				        if (duplicateOf != null) {
					        // Visually inactive while shadowed, without overwriting the connection's stored active flag.
					        duplicateReasons.put(binding.connection(), duplicateOf);
					        binding.activeCheckbox().setValue(false);
					        binding.activeCheckbox().setReadOnly(true);
				        } else {
					        binding.activeCheckbox().setValue(binding.connection().isActive());
					        binding.activeCheckbox().setReadOnly(formReadOnly);
				        }
				        applyUrlHelper(binding.urlField(), duplicateOf, capturedLocale);
			        }
		        }));
	}

	private static void applyUrlHelper(TextField urlField, String duplicateOfUrl, Locale locale) {
		if (duplicateOfUrl == null || duplicateOfUrl.isBlank()) {
			urlField.setHelperComponent(null);
			urlField.setHelperText(Translator.translate("Config.EventForwardingURLHelp", locale));
		} else {
			Span warning = new Span(Translator.translate("Config.DuplicateForwardingDisabled", locale,
			        duplicateOfUrl));
			warning.getStyle().set("color", "var(--lumo-error-text-color)");
			urlField.setHelperText(null);
			urlField.setHelperComponent(warning);
		}
	}
}