/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.data.config;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Blob;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TimeZone;

import javax.persistence.Cacheable;
import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.Transient;

import org.hibernate.engine.jdbc.BlobProxy;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonProperty.Access;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import app.owlcms.Main;
import app.owlcms.access.AccessMode;
import app.owlcms.access.PinHashes;
import app.owlcms.apputils.AccessUtils;
import app.owlcms.audit.AuditIntegrity;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.audit.AuditSigningKey;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.jpa.LocaleAttributeConverter;
import app.owlcms.data.jpa.SingletonSaves;
import app.owlcms.data.records.RecordConfig;
import app.owlcms.servlet.FileServlet;
import app.owlcms.utils.ResourceWalker;
import app.owlcms.utils.StartupUtils;
import ch.qos.logback.classic.Logger;
import io.moquette.broker.config.IConfig;

/**
 * Class Config.
 */
@Cacheable

// must be listed in app.owlcms.data.jpa.JPAService.entityClassNames()
@Entity
@JsonIgnoreProperties(ignoreUnknown = true, value = { "hibernateLazyInitializer", "logger" })
@JsonInclude(Include.NON_NULL)
public class Config {

	public static final String FAKE_PIN = "\u25CF\u25CF\u25CF\u25CF\u25CF\u25CF\u25CF\u25CF\u25CF\u25CF";
	public static final int SHORT_TEAM_LENGTH = 6;
	private static volatile Config current;
	@JsonAutoDetect(
	        fieldVisibility = JsonAutoDetect.Visibility.ANY,
	        getterVisibility = JsonAutoDetect.Visibility.NONE,
	        isGetterVisibility = JsonAutoDetect.Visibility.NONE,
	        setterVisibility = JsonAutoDetect.Visibility.NONE)
	private abstract static class StoredForwardingConnectionMixin {
	}

	private static final ObjectMapper FEATURE_SWITCH_JSON_MAPPER = JsonMapper.builder()
	        .addMixIn(ForwardingConnection.class, StoredForwardingConnectionMixin.class)
	        .build();
	private static final TypeReference<LinkedHashMap<String, Boolean>> FEATURE_SWITCH_JSON_TYPE = new TypeReference<>() {
	};
	private static final TypeReference<List<ForwardingConnection>> FORWARDING_CONNECTIONS_JSON_TYPE = new TypeReference<>() {
	};
	final static private Logger logger = (Logger) LoggerFactory.getLogger(Config.class);

	/**
	 * Gets the current.
	 *
	 * @return the current
	 */
	public static synchronized Config getCurrent() {
		if (current == null) {
			List<Config> all = ConfigRepository.findAll();
			if (all.size() > 1) {
				logger.error("found {} Config", all.size());
			}
			current = all.get(0);
		}
		current.setSkipReading(false);
		return current;
	}

	public static void initConfig() {
		if (ConfigRepository.findAll().isEmpty()) {
			Config config = new Config();
			config.setMqttInternal(true);
			ConfigRepository.create(config, AuditOrigin.system("startup"));
		}
		migrateCurrentFeatureSwitchesToJson();
		migrateCurrentForwardingConnectionsToJson();

		// creates the default row if there is none
		RecordConfig.getCurrent();

		Competition.loadTimingConfig();
	}

	private static void migrateCurrentFeatureSwitchesToJson() {
		if (ConfigRepository.loadForEdit().migrateFeatureSwitchesToJson()) {
			ConfigRepository.apply(Config::migrateFeatureSwitchesToJson, AuditOrigin.system("startup migration"));
		}
	}

	private static void migrateCurrentForwardingConnectionsToJson() {
		if (ConfigRepository.loadForEdit().prepareForwardingConnections()) {
			ConfigRepository.apply(Config::prepareForwardingConnections, AuditOrigin.system("startup migration"));
		}
	}

	/**
	 * TEST SETUP ONLY. Replaces the stored settings without the stale-save check: a page that loaded the settings
	 * earlier is not detected. Application code must use {@link ConfigRepository#saveEdited} (forms),
	 * {@link ConfigRepository#apply} (immediate changes), {@link ConfigRepository#create} (first creation) or
	 * {@link ConfigRepository#replaceForImport} (database import).
	 */
	public static Config setCurrentTesting(Config config) {
		return setCurrentTesting(config, AuditOrigin.system("test"));
	}

	/**
	 * TEST SETUP ONLY, see {@link #setCurrentTesting(Config)}.
	 *
	 * @param origin who saved and from where; used to audit an access-mode change and the accounts it creates
	 */
	public static Config setCurrentTesting(Config config, AuditOrigin origin) {
		return ConfigRepository.replace(config, origin);
	}

	/** The published instance, without loading it. */
	static Config peekCurrent() {
		return current;
	}

	/** Replaces the published instance; called by the repository under the save lock, after the commit. */
	static void publish(Config config) {
		current = config;
	}

	/** Normalizations run before every save. */
	void prepareForSave() {
		migrateFeatureSwitchesToJson();
		prepareForwardingConnections();
		protectForwardingKeys();
	}

	/**
	 * Copies the state that lives only in memory from the instance it replaces.
	 *
	 * @param includeForwardingActivity false when this instance carries its own (edited) forwarding activity
	 */
	void copyRuntimeStateFrom(Config source, boolean includeForwardingActivity) {
		if (source == null || source == this) {
			return;
		}
		if (includeForwardingActivity) {
			this.managedForwardingActivity = source.managedForwardingActivity;
		}
		this.mqttConfig = source.mqttConfig;
		this.traceMemory = source.traceMemory;
		this.useCompetitionDate = source.useCompetitionDate;
	}

	Map<String, Boolean> getManagedForwardingActivity() {
		return this.managedForwardingActivity;
	}

	void setManagedForwardingActivity(Map<String, Boolean> activity) {
		this.managedForwardingActivity = activity;
	}

	/** When the stored row was last saved (epoch milliseconds); null if never saved since this check exists. */
	@JsonIgnore
	public Long getLastSavedAt() {
		return this.lastSavedAt;
	}

	/** Who made the last save of the stored row. */
	@JsonIgnore
	public String getLastSavedBy() {
		return this.lastSavedBy;
	}

	/**
	 * Marks this instance as saved now. Persistence use only (repository, import, migrations).
	 *
	 * @param previous the stamp of the row being replaced, null if none
	 */
	public void stamp(AuditOrigin origin, Long previous) {
		this.lastSavedAt = SingletonSaves.nextStamp(previous);
		this.lastSavedBy = SingletonSaves.savedByLabel(origin);
	}

	@Id
	Long id = 1L; // is a singleton. if we ever create a new one it should merge.
	@Column(columnDefinition = "boolean default false")
	private boolean clearZip;
	@Convert(converter = LocaleAttributeConverter.class)
	private Locale defaultLocale = null;
	private String pin;
	private String displayPin;
	private String ipAccessList;
	private String ipDisplayList;
	@Enumerated(EnumType.STRING)
	private AccessMode accessMode;
	/** The IWF compliance check is on; see {@link #isIwfComplianceChecked()}. */
	@Column(name = "iwfCompliance")
	private Boolean iwfCompliance;
	/** Imports from the Preparation page are allowed; see {@link #allowsImports()}. */
	@Column(name = "importsAllowed")
	private Boolean importsAllowed;
	/** Remembered logins are allowed until midnight; unset in older databases means allowed. */
	@Column(name = "rememberAccountLogins", columnDefinition = "boolean default true")
	private Boolean rememberAccountLogins = true;
	private String mqttPort;
	private String mqttUserName;
	private String mqttPassword;
	/**
	 * Local Override: a zip file that is used to override resources, stored as a blob
	 */
	@Lob
	@Column(name = "localcontent", nullable = true)
	private Blob localOverride;
	private String publicResultsURL;
	private String defaultPaperSize;
	private String updatekey;
	private String videoDataURL;
	private String videoDataKey;
	@Lob
	@Column(name = "forwardingDestinationsJson")
	private String forwardingDestinationsJson;
	@Transient
	@JsonIgnore
	private volatile Map<String, Boolean> managedForwardingActivity = Map.of();
	private String salt;
	private String timeZoneId;
	@Transient
	private Boolean traceMemory;
	@Transient
	@JsonIgnore
	private boolean skipReading;
	private String featureSwitches;
	@Lob
	@Column(name = "featureSwitchJson")
	private String featureSwitchJson;
	@Column(columnDefinition = "boolean default false")
	private boolean localTemplatesOnly;
	@Transient
	@JsonIgnore
	private Boolean useCompetitionDate;
	@Column(columnDefinition = "boolean default true")
	private Boolean mqttInternal = true;
	@Column(columnDefinition = "varchar(255) default 'css/transparent'")
	private String stylesDirectory;
	@Column(name = "videoStylesDirectory", columnDefinition = "varchar(255) default 'css/transparent'")
	private String videoStylesDirectory;
	@Column(name = "publicStylesDirectory", columnDefinition = "varchar(255) default 'css/nogrid'")
	private String publicStylesDirectory;
	@Transient
	@JsonIgnore
	private IConfig mqttConfig;
	private String videoColorOverrides;
	private Boolean enableColorOverrides;
	/** Stale-save check: time of the last save of this row (epoch ms). Never exported. */
	@JsonIgnore
	private Long lastSavedAt;
	/** Stale-save check: who made the last save of this row. Never exported. */
	@JsonIgnore
	private String lastSavedBy;
	
	/**
	 * OWLCMS application version - export-only field set at time of V2 export
	 * Not stored in database, not read on import
	 */
	@Transient
	@JsonProperty(access = Access.READ_ONLY)
	private String appVersion;

	public String computeSalt() {
		this.setSalt(null);
		return Integer.toHexString(new Random(System.currentTimeMillis()).nextInt());
	}

	public String encodeUserPassword(String password, String storedPassword) {
		String encodedPassword = AccessUtils.encodePin(password, storedPassword, true);
		return encodedPassword;
	}

	@Override
	public boolean equals(Object obj) {
		// https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
		if (this == obj) {
			return true;
		}
		if ((obj == null) || (getClass() != obj.getClass())) {
			return false;
		}
		Config other = (Config) obj;
		return this.id != null && this.id.equals(other.getId());
	}

	public boolean featureSwitch(FeatureSwitch featureSwitch) {
		if (featureSwitch == FeatureSwitch.COMPETITION_DIRECTOR_PAGE && isAccountsMode()) {
			return true;
		}
		Boolean configuredValue = getEffectiveFeatureSwitches().get(featureSwitch.getId());
		return configuredValue != null ? configuredValue : featureSwitchDefault(featureSwitch);
	}

	public Boolean getIwfCompliance() {
		return this.iwfCompliance;
	}

	public void setIwfCompliance(Boolean iwfCompliance) {
		this.iwfCompliance = iwfCompliance;
	}

	public Boolean getImportsAllowed() {
		return this.importsAllowed;
	}

	public void setImportsAllowed(Boolean importsAllowed) {
		this.importsAllowed = importsAllowed;
	}

	public Boolean getRememberAccountLogins() {
		return this.rememberAccountLogins;
	}

	public void setRememberAccountLogins(Boolean rememberAccountLogins) {
		this.rememberAccountLogins = rememberAccountLogins;
	}

	/** @deprecated use {@link #allowsRememberedLogins()}; the stored setting covers both access modes */
	@JsonIgnore
	@Deprecated
	public boolean allowsRememberedAccountLogins() {
		return allowsRememberedLogins();
	}

	/** @return true unless remembered logins were explicitly disabled */
	@JsonIgnore
	public boolean allowsRememberedLogins() {
		return !Boolean.FALSE.equals(this.rememberAccountLogins);
	}

	/**
	 * Registration, SBDE and database imports started from the Preparation page. Unset (older databases and exports)
	 * means allowed.
	 */
	@JsonIgnore
	public boolean allowsImports() {
		return !Boolean.FALSE.equals(this.importsAllowed);
	}

	/**
	 * IWF compliance is a check, not a mode: when on, OWLCMS reports the requirements that are not met (see
	 * {@code IwfComplianceCheck}).
	 *
	 * @return the stored value
	 */
	@JsonIgnore
	public boolean isIwfComplianceChecked() {
		return Boolean.TRUE.equals(this.iwfCompliance);
	}

	private boolean featureSwitchDefault(FeatureSwitch featureSwitch) {
		return featureSwitch.isEnabledByDefault();
	}

	@JsonIgnore
	public boolean isRecordRepository() {
		return featureSwitch(FeatureSwitch.RECORD_REPOSITORY);
	}

	boolean migrateFeatureSwitchesToJson() {
		if (this.featureSwitchJson != null && !this.featureSwitchJson.isBlank()) {
			// drop the switches that no longer exist, so that they are not read again (with a warning) on every check
			// and not carried over by an export
			String known = writeFeatureSwitchJson(readFeatureSwitchJson(this.featureSwitchJson));
			if (Objects.equals(known, this.featureSwitchJson)) {
				return false;
			}
			logger.info("removed unknown feature switches from the stored configuration");
			this.featureSwitchJson = known;
			this.featureSwitches = known != null ? toLegacyFeatureSwitchString(readFeatureSwitchJson(known)) : null;
			return true;
		}
		LinkedHashMap<String, Boolean> switches = parseLegacyFeatureSwitches(this.featureSwitches);
		if (switches.isEmpty()) {
			return false;
		}
		this.featureSwitchJson = writeFeatureSwitchJson(switches);
		this.featureSwitches = toLegacyFeatureSwitchString(switches);
		return true;
	}

	boolean migrateForwardingConnectionsToJson() {
		if (this.forwardingDestinationsJson != null) {
			clearLegacyForwardingConnections();
			return false;
		}
		List<ForwardingConnection> connections = new ArrayList<>();
		addLegacyForwardingConnection(connections, this.publicResultsURL, this.updatekey);
		addLegacyForwardingConnection(connections, this.videoDataURL, this.videoDataKey);
		this.forwardingDestinationsJson = writeForwardingConnectionsJson(normalizeForwardingConnections(connections));
		clearLegacyForwardingConnections();
		return true;
	}

	private boolean prepareForwardingConnections() {
		boolean changed = migrateForwardingConnectionsToJson();
		return stripControlPanelManagedConnections() || changed;
	}

	/**
	 * Stores the forwarding update keys as the mode in force requires: encrypted with the audit key in accounts mode,
	 * plain text in PIN mode. Runs at every save, so switching modes and newly entered keys are covered. No effect until
	 * the audit key is loaded at startup.
	 */
	private void protectForwardingKeys() {
		if (!AuditIntegrity.isInitialized()) {
			return;
		}
		AuditSigningKey key = AuditIntegrity.current().signingKey();
		reencryptForwardingKeys(key, isAccountsMode() ? key : null);
	}

	/**
	 * The hook for a change of protection: re-stores every forwarding update key. See
	 * {@link ForwardingKeyCipher#reencrypt}.
	 *
	 * @param oldKey the key that protected the values, null if they were plain text
	 * @param newKey the key that must protect them, null for plain text
	 * @return true if a stored value changed
	 */
	boolean reencryptForwardingKeys(AuditSigningKey oldKey, AuditSigningKey newKey) {
		if (this.forwardingDestinationsJson == null) {
			return false;
		}
		List<ForwardingConnection> connections = readForwardingConnectionsJson(this.forwardingDestinationsJson);
		boolean changed = false;
		for (ForwardingConnection connection : connections) {
			changed |= connection.reencryptUpdateKey(oldKey, newKey);
		}
		if (changed) {
			this.forwardingDestinationsJson = writeForwardingConnectionsJson(connections);
		}
		return changed;
	}

	/**
	 * At startup, once the audit key is loaded: stores the forwarding update keys for the mode in force. After a new
	 * audit key was activated, the values protected by the key it replaced are re-encrypted with the new one; plain
	 * values left by earlier versions are encrypted in accounts mode.
	 */
	public static void protectForwardingKeysAtStartup() {
		AuditIntegrity.State state = AuditIntegrity.current();
		AuditSigningKey key = state.signingKey();
		AuditSigningKey oldKey = state.replacedKey() != null ? state.replacedKey() : key;
		Config probe = ConfigRepository.loadForEdit();
		if (probe.reencryptForwardingKeys(oldKey, probe.isAccountsMode() ? key : null)) {
			ConfigRepository.apply(c -> c.reencryptForwardingKeys(oldKey, c.isAccountsMode() ? key : null),
			        AuditOrigin.system("startup"));
			logger.info("forwarding update keys stored for {} mode{}", probe.getParamAccessMode(),
			        state.replacedKey() != null ? ", re-encrypted with the new audit key" : "");
		}
	}

	/**
	 * Control-panel-managed connections come from the current launch environment and must not be persisted or exported.
	 * Remove any legacy entries that were previously stored in the database or imported from an older JSON export.
	 */
	private boolean stripControlPanelManagedConnections() {
		if (this.forwardingDestinationsJson == null || this.forwardingDestinationsJson.isBlank()) {
			return false;
		}
		List<ForwardingConnection> connections = readForwardingConnectionsJson(this.forwardingDestinationsJson);
		boolean removed = connections.removeIf(connection -> connection == null || connection.isControlPanelManaged());
		if (removed) {
			this.forwardingDestinationsJson = writeForwardingConnectionsJson(normalizeForwardingConnections(connections));
		}
		return removed;
	}

	/**
	 * Build the runtime-only environment forwarding connections ({@code OWLCMS_TRACKER}, {@code OWLCMS_REMOTE},
	 * {@code OWLCMS_VIDEODATA}) for the current process. Never persisted or exported.
	 *
	 * {@code OWLCMS_TRACKER} is the built-in tracker started with owlcms. It comes first, so its key is the one used when
	 * another connection has the same address.
	 */
	private List<ForwardingConnection> runtimeEnvironmentConnections() {
		Map<String, ForwardingConnection> byUrl = new LinkedHashMap<>();
		String trackerUrl = normalizeForwardingUrl(StartupUtils.getStringParam("tracker"));
		if (trackerUrl != null) {
			boolean controlPanelManaged = isControlPanelLaunch() && isLoopbackUrl(trackerUrl);
			boolean active = this.managedForwardingActivity.getOrDefault(trackerUrl, true);
			byUrl.put(trackerUrl, new ForwardingConnection(trackerUrl,
			        StartupUtils.getStringParam("trackerKey"), active, controlPanelManaged, true));
		}

		String remoteUrl = StartupUtils.getStringParam("remote");
		if (remoteUrl != null && !remoteUrl.isBlank()) {
			remoteUrl = normalizeForwardingUrl(remoteUrl.replaceFirst("/update$", ""));
			if (remoteUrl != null && !remoteUrl.equals(trackerUrl)) {
				boolean active = this.managedForwardingActivity.getOrDefault(remoteUrl, true);
				byUrl.put(remoteUrl, new ForwardingConnection(remoteUrl,
				        StartupUtils.getStringParam("updateKey"), active, false, true));
			}
		}

		String videoDataUrl = normalizeForwardingUrl(StartupUtils.getStringParam("videodata"));
		if (videoDataUrl != null && !videoDataUrl.equals(trackerUrl)) {
			boolean controlPanelManaged = isControlPanelLaunch() && isLoopbackUrl(videoDataUrl);
			boolean active = this.managedForwardingActivity.getOrDefault(videoDataUrl, true);
			byUrl.put(videoDataUrl, new ForwardingConnection(videoDataUrl,
			        StartupUtils.getStringParam("videoDataKey"), active, controlPanelManaged, true));
		}
		return new ArrayList<>(byUrl.values());
	}

	/**
	 * @return the address of the home page of the built-in tracker as seen from this computer, or null if owlcms was
	 *         started without it
	 */
	public static String getBuiltInTrackerPage() {
		String trackerUrl = normalizeForwardingUrl(StartupUtils.getStringParam("tracker"));
		return trackerUrl == null ? null : trackerUrl.replaceFirst("^ws", "http").replaceFirst("/ws$", "") + "/";
	}

	private static boolean isControlPanelLaunch() {
		// Control Panel sets OWLCMS_LAUNCHER on every launch (including --repl start via MainWrapper);
		// MainWrapper sets OWLCMS_CONTROLPANEL itself as a standalone fallback, so only OWLCMS_LAUNCHER distinguishes
		// a real Control Panel launch.
		String launcher = StartupUtils.getStringParam("launcher");
		return launcher != null && !launcher.isBlank();
	}

	private static boolean isLoopbackUrl(String url) {
		if (url == null) {
			return false;
		}
		try {
			String host = new URI(url).getHost();
			return "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host);
		} catch (URISyntaxException e) {
			return false;
		}
	}

	private static String normalizeForwardingUrl(String url) {
		return url == null || url.isBlank() ? null : url.trim().replaceFirst("/+$", "");
	}

	private static void addLegacyForwardingConnection(List<ForwardingConnection> connections, String url,
			String updateKey) {
		if (url != null && !url.isBlank()) {
			connections.add(ForwardingConnection.fromStored(url, updateKey, true, false));
		}
	}

	private void clearLegacyForwardingConnections() {
		this.publicResultsURL = null;
		this.updatekey = null;
		this.videoDataURL = null;
		this.videoDataKey = null;
	}

	private static List<ForwardingConnection> readForwardingConnectionsJson(String json) {
		if (json == null || json.isBlank()) {
			return new ArrayList<>();
		}
		try {
			return FEATURE_SWITCH_JSON_MAPPER.readValue(json, FORWARDING_CONNECTIONS_JSON_TYPE);
		} catch (JacksonException e) {
			throw new IllegalArgumentException("Invalid forwarding destinations JSON", e);
		}
	}

	private static String writeForwardingConnectionsJson(List<ForwardingConnection> connections) {
		try {
			return FEATURE_SWITCH_JSON_MAPPER.writeValueAsString(connections != null ? connections : List.of());
		} catch (JacksonException e) {
			throw new IllegalStateException("Unable to write forwarding destinations JSON", e);
		}
	}

	private static List<ForwardingConnection> normalizeForwardingConnections(List<ForwardingConnection> connections) {
		Map<String, ForwardingConnection> connectionsByUrl = new LinkedHashMap<>();
		if (connections == null) {
			return new ArrayList<>();
		}
		for (ForwardingConnection connection : connections) {
			if (connection == null || connection.getUrl() == null || connection.getUrl().isBlank()) {
				continue;
			}
			String url = normalizeForwardingUrl(connection.getUrl());
			ForwardingConnection normalized = new ForwardingConnection(connection);
			normalized.setUrl(url);
			connectionsByUrl.put(url, normalized);
		}
		return new ArrayList<>(connectionsByUrl.values());
	}

	private LinkedHashMap<String, Boolean> getEffectiveFeatureSwitches() {
		LinkedHashMap<String, Boolean> effectiveSwitches = new LinkedHashMap<>(getConfiguredFeatureSwitches());
		effectiveSwitches.putAll(startupFeatureSwitches());
		return effectiveSwitches;
	}

	private static volatile String startupFeatureSwitchParam;
	private static volatile Map<String, Boolean> startupFeatureSwitches = Map.of();

	/**
	 * The featureSwitches startup parameter (OWLCMS_FEATURESWITCHES), parsed once: an unknown switch name is reported
	 * once, not on every feature switch check.
	 */
	private static Map<String, Boolean> startupFeatureSwitches() {
		String param = StartupUtils.getStringParam("featureSwitches");
		if (!Objects.equals(param, startupFeatureSwitchParam)) {
			startupFeatureSwitches = Map.copyOf(parseLegacyFeatureSwitches(param));
			startupFeatureSwitchParam = param;
		}
		return startupFeatureSwitches;
	}

	private LinkedHashMap<String, Boolean> getConfiguredFeatureSwitches() {
		if (this.featureSwitchJson != null && !this.featureSwitchJson.isBlank()) {
			return readFeatureSwitchJson(this.featureSwitchJson);
		}
		return parseLegacyFeatureSwitches(this.featureSwitches);
	}

	private static LinkedHashMap<String, Boolean> parseLegacyFeatureSwitches(String featureSwitches) {
		LinkedHashMap<String, Boolean> switches = new LinkedHashMap<>();
		if (featureSwitches == null || featureSwitches.isBlank()) {
			return switches;
		}
		String[] parts = featureSwitches.split("[,; ]");
		for (String part : parts) {
			String token = part.trim();
			if (token.isBlank()) {
				continue;
			}
			boolean enabled = !token.startsWith("-");
			String id = enabled ? token : token.substring(1);
			FeatureSwitch.fromId(id).ifPresentOrElse(
			        featureSwitch -> switches.put(featureSwitch.getId(), enabled),
			        () -> logger.warn("Ignoring unknown feature switch '{}'", token));
		}
		return switches;
	}

	private static LinkedHashMap<String, Boolean> readFeatureSwitchJson(String featureSwitchJson) {
		LinkedHashMap<String, Boolean> switches = new LinkedHashMap<>();
		if (featureSwitchJson == null || featureSwitchJson.isBlank()) {
			return switches;
		}
		try {
			LinkedHashMap<String, Boolean> parsed = FEATURE_SWITCH_JSON_MAPPER.readValue(featureSwitchJson,
			        FEATURE_SWITCH_JSON_TYPE);
			for (Map.Entry<String, Boolean> entry : parsed.entrySet()) {
				FeatureSwitch.fromId(entry.getKey()).ifPresentOrElse(
				        featureSwitch -> switches.put(featureSwitch.getId(), Boolean.TRUE.equals(entry.getValue())),
				        () -> logger.warn("Ignoring unknown feature switch '{}' in JSON", entry.getKey()));
			}
		} catch (JacksonException e) {
			throw new IllegalArgumentException("Invalid feature switch JSON", e);
		}
		return switches;
	}

	private static String writeFeatureSwitchJson(LinkedHashMap<String, Boolean> switches) {
		if (switches.isEmpty()) {
			return null;
		}
		try {
			return FEATURE_SWITCH_JSON_MAPPER.writeValueAsString(switches);
		} catch (JacksonException e) {
			throw new IllegalStateException("Unable to write feature switch JSON", e);
		}
	}

	private static String toLegacyFeatureSwitchString(LinkedHashMap<String, Boolean> switches) {
		if (switches.isEmpty()) {
			return null;
		}
		return switches.entrySet().stream()
		        .map(entry -> Boolean.TRUE.equals(entry.getValue()) ? entry.getKey() : "-" + entry.getKey())
		        .collect(java.util.stream.Collectors.joining(","));
	}

	/**
	 * Gets the default locale.
	 *
	 * @return the default locale
	 */
	public Locale getDefaultLocale() {
		return this.defaultLocale;
	}

	public String getDefaultPaperSize() {
		return this.defaultPaperSize;
	}

	public String getDisplayPin() {
		return this.displayPin;
	}

	@JsonIgnore
	public String getDisplayPinForField() {
		if (getDisplayPin() == null) {
			return "";
		} else {
			return FAKE_PIN;
		}
	}

	public String getFeatureSwitches() {
		if ((this.featureSwitches == null || this.featureSwitches.isBlank())
		        && this.featureSwitchJson != null && !this.featureSwitchJson.isBlank()) {
			return toLegacyFeatureSwitchString(readFeatureSwitchJson(this.featureSwitchJson));
		}
		return this.featureSwitches;
	}

	public String getFeatureSwitchJson() {
		migrateFeatureSwitchesToJson();
		return this.featureSwitchJson;
	}

	public List<ForwardingConnection> getForwardingDestinations() {
		prepareForwardingConnections();
		return readForwardingConnectionsJson(this.forwardingDestinationsJson);
	}

	@JsonIgnore
	public List<ForwardingConnection> getEffectiveForwardingDestinations() {
		List<ForwardingConnection> connections = new ArrayList<>();
		Set<String> managedUrls = new HashSet<>();
		for (ForwardingConnection managed : runtimeEnvironmentConnections()) {
			String managedUrl = normalizeForwardingUrl(managed.getUrl());
			if (managedUrl != null) {
				managedUrls.add(managedUrl);
			}
			connections.add(managed);
		}
		for (ForwardingConnection persisted : getForwardingDestinations()) {
			String persistedUrl = normalizeForwardingUrl(persisted.getUrl());
			if (persistedUrl != null && !managedUrls.contains(persistedUrl)) {
				connections.add(persisted);
			}
		}
		return connections;
	}

	public boolean getFeatureSwitchValue(FeatureSwitch featureSwitch) {
		return getConfiguredFeatureSwitches().getOrDefault(featureSwitch.getId(), featureSwitchDefault(featureSwitch));
	}

	public void setFeatureSwitchValue(FeatureSwitch featureSwitch, boolean enabled) {
		LinkedHashMap<String, Boolean> switches = getConfiguredFeatureSwitches();
		if (featureSwitch != FeatureSwitch.COMPETITION_DIRECTOR_PAGE && enabled == featureSwitch.isEnabledByDefault()) {
			switches.remove(featureSwitch.getId());
		} else {
			switches.put(featureSwitch.getId(), enabled);
		}
		setFeatureSwitches(switches);
	}

	/**
	 * Gets the id.
	 *
	 * @return the id
	 */
	public Long getId() {
		return this.id;
	}

	/** The mode stored in the database; exported, so an import restores it like every other setting. */
	public AccessMode getAccessMode() {
		return this.accessMode != null ? this.accessMode : AccessMode.PIN;
	}

	public void setAccessMode(AccessMode accessMode) {
		this.accessMode = accessMode;
	}

	/** The mode in force: the stored mode, PIN when never set. */
	@JsonIgnore
	public AccessMode getParamAccessMode() {
		return effectiveAccessMode(this.accessMode);
	}

	/** @return the mode in force for the given stored value */
	public static AccessMode effectiveAccessMode(AccessMode stored) {
		return stored != null ? stored : AccessMode.PIN;
	}

	@JsonIgnore
	public boolean isAccountsMode() {
		return getParamAccessMode() == AccessMode.ACCOUNTS;
	}

	public String getIpAccessList() {
		return this.ipAccessList;
	}

	public String getIpDisplayList() {
		return this.ipDisplayList;
	}

	/**
	 * Gets the locale.
	 *
	 * @return the locale
	 */
	@JsonIgnore
	public Locale getLocale() {
		return getDefaultLocale();
	}

	/**
	 * @return zip file containing a zipped ./local structure to override resources
	 * @throws SQLException
	 */
	public byte[] getLocalZipBlob() {
		logger.debug("getLocalZipBlob skip={} localOverride={}", this.skipReading, this.localOverride);
		if (this.localOverride == null || this.skipReading) {
			return null;
		}

		return JPAService.runInTransaction(em -> {
			try {
				logger.debug("getLocalZipBlob before find");
				Config thisConfig = em.find(Config.class, this.id);
				logger.debug("getLocalZipBlob thisConfig.localOverride {}", thisConfig.localOverride.length());
				byte[] res = thisConfig.localOverride.getBytes(1, (int) thisConfig.localOverride.length());
				return res;
			} catch (SQLException e) {
				em.getTransaction().rollback();
				em.close();
				throw new RuntimeException(e);
			}
		});

	}

	public IConfig getMqttConfig() {
		return this.mqttConfig;
	}

	public Boolean getMqttInternal() {
		return this.mqttInternal;
	}

	public String getMqttPassword() {
		return this.mqttPassword;
	}

	@JsonIgnore
	public String getMqttPasswordForField() {
		if (getMqttPassword() == null) {
			return "";
		} else {
			return FAKE_PIN;
		}
	}

	public String getMqttPort() {
		return this.mqttPort;
	}

	public String getMqttUserName() {
		return this.mqttUserName;
	}

	/**
	 * @return the current whitelist.
	 */
	@JsonIgnore
	public String getParamAccessList() {
		String uAccessList = StartupUtils.getStringParam("ip");
		if (uAccessList == null) {
			// use access list from database
			uAccessList = Config.getCurrent().ipAccessList;
			if (uAccessList == null || uAccessList.isBlank()) {
				uAccessList = null;
			}
		}
		return uAccessList;
	}

	@JsonIgnore
	public String getParamDecisionUrl() {
		String paramPublicResultsURL = getParamPublicResultsURL();
		if (paramPublicResultsURL == null) {
			return null;
		}
		// WebSocket URLs don't need path suffixes - message type is in the JSON payload
		if (paramPublicResultsURL.startsWith("ws://") || paramPublicResultsURL.startsWith("wss://")) {
			return paramPublicResultsURL;
		}
		return paramPublicResultsURL + "/decision";
	}

	@JsonIgnore
	public String getParamDisplayList() {
		String uAccessList = StartupUtils.getStringParam("displayList");
		if (uAccessList == null) {
			// use access list from database
			uAccessList = Config.getCurrent().getIpDisplayList();
			if (uAccessList == null || uAccessList.isBlank()) {
				uAccessList = null;
			}
		}
		return uAccessList;
	}

	/**
	 * @return the current password.
	 */
	@JsonIgnore
	public String getParamDisplayPin() {
		String uPin = StartupUtils.getStringParam("displayPin");
		if (uPin == null) {
			// // not defined in environment
			// // use pin from database, which is either empty (no password required)
			// // or current.
			// uPin = Config.getCurrent().getDisplayPin();
			// // logger.debug("pin = {}", uPin);
			// if (uPin == null || uPin.isBlank()) {
			// return null;
			// } else {
			// return uPin; // what is in the database is already encrypted
			// }
			return null;
		} else if (uPin.isBlank()) {
			// no password will be expected
			return null;
		} else {
			return uPin;
		}
	}

	@JsonIgnore
	public boolean getParamMqttInternal() {
		if (Main.isMqttPortInUse()) {
			return false;
		}
		Boolean enableInternal = StartupUtils.getBooleanParamOrElseNull("enableEmbeddedMqtt");
		if (enableInternal != null) {
			return enableInternal;
		} else {
			return isMqttInternal();
		}
	}

	@JsonIgnore
	public boolean getParamEventForwardingEnabled() {
		Boolean enabled = StartupUtils.getBooleanParamOrElseNull("enableEventForwarding");
		return enabled == null || enabled;
	}

	/**
	 * @return the current mqtt server.
	 */
	@JsonIgnore
	public String getParamMqttPassword() {
		// get non-encrypted password
		String param = StartupUtils.getStringParam("mqttPassword");
		// don't get from the database - useless because encrypted
		// if (param == null) {
		// // get from database
		// param = Config.getCurrent().getMqttPassword();
		// if (param == null || param.isBlank()) {
		// param = null;
		// }
		// }
		return param;
	}

	/**
	 * @return the current mqtt port.
	 */
	@JsonIgnore
	public String getParamMqttPort() {
		String param = StartupUtils.getStringParam("mqttPort");
		if (param == null) {
			// get from database
			param = Config.getCurrent().getMqttPort();
			if (param == null || param.isBlank()) {
				param = "1883";
			}
		}
		return param;
	}

	/**
	 * @return the configured MQTT-over-WebSocket port (if provided via env/args)
	 */
	@JsonIgnore
	public String getParamMqttWsPort() {
		String param = StartupUtils.getStringParam("mqttWsPort");
		if (param == null) {
			return "9090";
		}
		return param;
	}

	/**
	 * @return the current mqtt server.
	 */
	@JsonIgnore
	public String getParamMqttServer() {
		String param = StartupUtils.getStringParam("mqttServer");
		return param;
	}

	/**
	 * @return the current mqtt server.
	 */
	@JsonIgnore
	public String getParamMqttUserName() {
		String param = StartupUtils.getStringParam("mqttUserName");
		if (param == null) {
			// get from database
			param = Config.getCurrent().getMqttUserName();
			if (param == null || param.isBlank()) {
				param = null;
			}
		}
		return param;
	}

	/**
	 * @return the current password.
	 */
	@JsonIgnore
	public String getParamPin() {
		String uPin = StartupUtils.getStringParam("pin");
		if (uPin == null) {
			// not defined in environment
			// use pin from database, which is either empty (no password required)
			// or legacy (not crypted) or current.
			// uPin = Config.getCurrent().getPin();
			// logger.debug("getParamPin uPin = {}", uPin);
			// if (uPin == null || uPin.isBlank() || uPin.trim().contentEquals(FAKE_PIN)) {
			// logger.debug("no uPin");
			// return null;
			// } else if (uPin.length() < 64) {
			// // assume legacy
			// logger.debug("legacy uPin");
			// String encodedPin = AccessUtils.encodePin(uPin, Config.getCurrent().getPin(), false);
			// return encodedPin;
			// } else {
			// logger.debug("encrypted uPin");
			// return uPin; // what is in the database is already encrypted
			// }
			return null;
		} else if (uPin.isBlank()) {
			// no password will be expected
			return null;
		} else {
			logger.debug("param uPin {}", uPin);
			return uPin;
		}
	}

	/**
	 * @return the public results url stored in the database, except if overridden by system property or envariable.
	 */
	@JsonIgnore
	public String getParamPublicResultsURL() {
		String uURL = StartupUtils.getStringParam("remote");
		if (uURL != null) {
			// old configs with environment variable may still have a trailing /update.
			uURL = uURL.replaceFirst("/update$", "");
			return uURL;
		} else {
			uURL = this.getPublicResultsURL();
			if (uURL == null || uURL.isBlank()) {
				return null;
			} else {
				// user may have copied URL with trailing /
				uURL = uURL.replaceFirst("/$", "");
				return uURL;
			}
		}
	}

	@JsonIgnore
	public String getParamStylesDir() {
		String param = StartupUtils.getStringParam("stylesDir");
		if (param == null || param.isBlank()) {
			// get from database
			param = Config.getCurrent().getStylesDirectory();
			if (param == null || param.isBlank()) {
				param = "css/nogrid";
			}
		}
		// to keep they old styles, users must move them to css/ and update the stylesDir setting.
		Path ldpd = ResourceWalker.getLocalDirPath();
		boolean legacyStyles = false;
		if (ldpd != null) {
			Path ldp = ldpd.resolve("styles");
			legacyStyles = Files.exists(ldp);
		}

		if (param.contentEquals("styles") && legacyStyles) {
			// if using the legacy styles, we want to force the conversion
			Main.getStartupLogger().error("Legacy styles found, forcing css/nogrid; must move folder to css folder");
			logger.error("Legacy styles found, forcing css/nogrid; must move folder to css folder");
			param = "css/nogrid";
		} else {
			if (param.startsWith("css/")) {
				param = param.substring("css/".length());
			}
			if (ldpd != null) {
				Path ldp = ldpd.resolve("css/" + param);
				boolean predefinedStyleName = isPredefinedStyle(param);
				if (!Files.exists(ldp) && !predefinedStyleName) {
					Main.getStartupLogger().error("{} does not exist, using default css/nogrid as default",
					        ldp.toAbsolutePath());
					logger./**/error("{} does not exist, using default css/nogrid as default", ldp.toAbsolutePath());
					param = "css/nogrid";
				}
			}
		}
		if (!param.startsWith("css/")) {
			param = "css/" + param;
		}
		return param;
	}

	@JsonIgnore
	public String getParamTimerUrl() {
		String paramPublicResultsURL = getParamPublicResultsURL();
		if (paramPublicResultsURL == null) {
			return null;
		}
		// WebSocket URLs don't need path suffixes - message type is in the JSON payload
		if (paramPublicResultsURL.startsWith("ws://") || paramPublicResultsURL.startsWith("wss://")) {
			return paramPublicResultsURL;
		}
		return paramPublicResultsURL + "/timer";
	}

	/**
	 * @return the updateKey stored in the database, except if overridden by system property or envariable.
	 */
	@JsonIgnore
	public String getParamUpdateKey() {
		String uKey = StartupUtils.getStringParam("updateKey");
		if (uKey == null) {
			// use key from database
			uKey = this.updatekey;
			if (uKey == null || uKey.isBlank()) {
				uKey = null;
			}
		}
		return uKey;
	}

	@JsonIgnore
	public String getParamUpdateUrl() {
		String publicResultsURLParam = getParamPublicResultsURL();
		if (publicResultsURLParam == null) {
			return null;
		}
		// WebSocket URLs don't need path suffixes - message type is in the JSON payload
		if (publicResultsURLParam.startsWith("ws://") || publicResultsURLParam.startsWith("wss://")) {
			return publicResultsURLParam;
		}
		return publicResultsURLParam + "/update";
	}

	@JsonIgnore
	public String getParamVideoDataDecisionUrl() {
		String paramVideoDataURL = getParamVideoDataURL();
		if (paramVideoDataURL == null) {
			return null;
		}
		// WebSocket URLs don't need path suffixes - message type is in the JSON payload
		if (paramVideoDataURL.startsWith("ws://") || paramVideoDataURL.startsWith("wss://")) {
			return paramVideoDataURL;
		}
		return paramVideoDataURL + "/decision";
	}

	/**
	 * @return the updateKey stored in the database, except if overridden by system property or envariable.
	 */
	@JsonIgnore
	public String getParamVideoDataKey() {
		String uKey = StartupUtils.getStringParam("videoDataKey");
		if (uKey == null) {
			// use key from database
			uKey = this.getVideoDataKey();
			if (uKey == null || uKey.isBlank()) {
				uKey = null;
			}
		}
		return uKey;
	}

	@JsonIgnore
	public String getParamVideoDataTimerUrl() {
		String paramVideoDataURL = getParamVideoDataURL();
		if (paramVideoDataURL == null) {
			return null;
		}
		// WebSocket URLs don't need path suffixes - message type is in the JSON payload
		if (paramVideoDataURL.startsWith("ws://") || paramVideoDataURL.startsWith("wss://")) {
			return paramVideoDataURL;
		}
		return paramVideoDataURL + "/timer";
	}

	@JsonIgnore
	public String getParamVideoDataUpdateUrl() {
		String paramVideoDataURL = getParamVideoDataURL();
		if (paramVideoDataURL == null) {
			return null;
		}
		// WebSocket URLs don't need path suffixes - message type is in the JSON payload
		if (paramVideoDataURL.startsWith("ws://") || paramVideoDataURL.startsWith("wss://")) {
			return paramVideoDataURL;
		}
		return paramVideoDataURL + "/update";
	}

	/**
	 * @return the public results url stored in the database, except if overridden by system property or envariable.
	 */
	@JsonIgnore
	public String getParamVideoDataURL() {
		String uURL = StartupUtils.getStringParam("videodata");
		if (uURL != null) {
			return uURL;
		} else {
			uURL = this.getVideoDataURL();
			if (uURL == null || uURL.isBlank()) {
				return null;
			} else {
				// user may have copied URL with trailing /
				uURL = uURL.replaceFirst("/$", "");
				return uURL;
			}
		}
	}

	@JsonIgnore
	public String getParamVideoStylesDir() {
		String param = StartupUtils.getStringParam("videoStylesDir");
		if (param == null || param.isBlank()) {
			// get from database
			param = Config.getCurrent().getVideoStylesDirectory();
			if (param == null || param.isBlank()) {
				param = "css/transparent";
			}
		}
		Path ldpd = ResourceWalker.getLocalDirPath();
		// accept and normalize old naming convention.
		if (param.startsWith("css/")) {
			param = param.substring("css/".length());
		}
		if (ldpd != null) {
			Path ldp = ldpd.resolve("css/" + param);
			boolean predefinedStyleName = isPredefinedStyle(param);
			if (!Files.exists(ldp) && !predefinedStyleName) {
				param = "css/nogrid";
				String message = "{} does not exist, using default css/nogrid as default video styles";
				Main.getStartupLogger().error(message, ldp.toAbsolutePath());
				logger./**/error(message, ldp.toAbsolutePath());
			}
		}
		if (!param.startsWith("css/")) {
			param = "css/" + param;
		}
		return param;
	}
	
	@JsonIgnore
	public String getParamPublicStylesDir() {
		String param = StartupUtils.getStringParam("publicStylesDir");
		if (param == null || param.isBlank()) {
			// get from database
			param = Config.getCurrent().getPublicStylesDirectory();
			if (param == null || param.isBlank()) {
				param = "css/nogrid";
			}
		}
		Path ldpd = ResourceWalker.getLocalDirPath();
		// accept and normalize old naming convention.
		if (param.startsWith("css/")) {
			param = param.substring("css/".length());
		}
		if (ldpd != null) {
			Path ldp = ldpd.resolve("css/" + param);
			boolean predefinedStyleName = isPredefinedStyle(param);
			if (!Files.exists(ldp) && !predefinedStyleName) {
				param = "css/nogrid";
				String message = "{} does not exist, using default css/nogrid as default video styles";
				Main.getStartupLogger().error(message, ldp.toAbsolutePath());
				logger./**/error(message, ldp.toAbsolutePath());
			}
		}
		if (!param.startsWith("css/")) {
			param = "css/" + param;
		}
		return param;
	}

	public String getPin() {
		return this.pin;
	}

	@JsonIgnore
	public String getPinForField() {
		if (getPin() == null) {
			return "";
		} else {
			return FAKE_PIN;
		}
	}

	@JsonProperty(access = Access.WRITE_ONLY)
	public String getPublicResultsURL() {
		return this.publicResultsURL;
	}

	public String getSalt() {
		return this.salt;
	}

	@JsonIgnore
	public String getPublicStylesDirBase() {
		String bd = getParamPublicStylesDir();
		if (bd.startsWith("css/")) {
			return bd.substring("css/".length());
		}
		return bd;
	}

	@JsonIgnore
	public String getStylesDirBase() {
		String bd = getParamStylesDir();
		if (bd.startsWith("css/")) {
			return bd.substring("css/".length());
		}
		return bd;
	}

	public String getStylesDirectory() {
		return this.stylesDirectory;
	}

	public TimeZone getTimeZone() {
		if (this.timeZoneId == null) {
			return null;
		} else {
			return TimeZone.getTimeZone(this.timeZoneId);
		}
	}

	@JsonProperty(access = Access.WRITE_ONLY)
	public String getUpdatekey() {
		return this.updatekey;
	}

	@JsonProperty(access = Access.WRITE_ONLY)
	public String getVideoDataKey() {
		return this.videoDataKey;
	}

	@JsonProperty(access = Access.WRITE_ONLY)
	public String getVideoDataURL() {
		return this.videoDataURL;
	}

	@JsonIgnore
	public String getVideoStylesDirBase() {
		String bd = getParamVideoStylesDir();
		if (bd.startsWith("css/")) {
			return bd.substring("css/".length());
		}
		return bd;
	}

	public String getVideoStylesDirectory() {
		return this.videoStylesDirectory;
	}

	@Override
	public int hashCode() {
		// https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
		return 31;
	}

	@JsonIgnore
	public boolean isClearZip() {
		if (this.localOverride == null) {
			this.clearZip = false;
		}
		return this.clearZip;
	}

	@JsonIgnore
	public boolean isIgnoreCaching() {
		return FileServlet.isIgnoreCaching();
	}

	public boolean isLocalTemplatesOnly() {
		return this.localTemplatesOnly || featureSwitch(FeatureSwitch.LOCAL_TEMPLATES_ONLY);
	}

	public boolean isMqttInternal() {
		return this.mqttInternal;
	}

	@JsonIgnore
	public boolean isTraceMemory() {
		if (this.traceMemory == null) {
			this.traceMemory = StartupUtils.getBooleanParam("traceMemory");
		}
		return Boolean.TRUE.equals(this.traceMemory);
	}

	@JsonIgnore
	public boolean isUseCompetitionDate() {
		if (this.useCompetitionDate == null) {
			this.useCompetitionDate = StartupUtils.getBooleanParamOrElseNull("useCompetitionDate");
		}
		// if not defined, use the competition date as stored in the database
		return this.useCompetitionDate != null ? this.useCompetitionDate : true;
	}

	public void setClearZip(boolean clearZipRequested) {
		this.clearZip = clearZipRequested;
	}

	public void setDefaultLocale(Locale defaultLocale) {
		this.defaultLocale = defaultLocale;
	}

	public void setDefaultPaperSize(String defaultPaperSize) {
		this.defaultPaperSize = defaultPaperSize;
	}

	public void setDisplayPin(String displayPin) {
		// logger.debug("setting displayPin {}",displayPin);
		this.displayPin = displayPin;
	}

	public void setDisplayPinForField(String displayPin) {
		// logger.debug("setDisplayPinForField with {}", displayPin);
		if (displayPin != null && displayPin.length() != 64 && displayPin != FAKE_PIN) {
			this.setDisplayPin(PinHashes.hash(displayPin));
		} else if (displayPin == null || displayPin.isBlank()) {
			logger.debug("empty {}", displayPin);
			this.setDisplayPin(null);
		}
	}

	public void setFeatureSwitches(String featureSwitches) {
		LinkedHashMap<String, Boolean> switches = parseLegacyFeatureSwitches(featureSwitches);
		setFeatureSwitches(switches);
	}

	public void setFeatureSwitchJson(String featureSwitchJson) {
		LinkedHashMap<String, Boolean> switches = readFeatureSwitchJson(featureSwitchJson);
		setFeatureSwitches(switches);
	}

	public void setForwardingDestinations(List<ForwardingConnection> forwardingDestinations) {
		List<ForwardingConnection> existingPersisted = getForwardingDestinations();
		List<ForwardingConnection> connections = normalizeForwardingConnections(forwardingDestinations);
		Map<String, Boolean> activity = new LinkedHashMap<>(this.managedForwardingActivity);
		Map<String, ForwardingConnection> runtimeByUrl = new LinkedHashMap<>();
		for (ForwardingConnection runtimeConnection : runtimeEnvironmentConnections()) {
			String url = normalizeForwardingUrl(runtimeConnection.getUrl());
			if (url != null) {
				runtimeByUrl.put(url, runtimeConnection);
			}
		}

		Map<String, ForwardingConnection> persistedByUrl = new LinkedHashMap<>();
		for (ForwardingConnection connection : connections) {
			String url = normalizeForwardingUrl(connection.getUrl());
			if (connection.isManaged()) {
				if (url != null && runtimeByUrl.containsKey(url)) {
					activity.put(url, connection.isActive());
				}
				continue;
			}
			if (url != null) {
				persistedByUrl.put(url, connection);
			}
		}
		// Keep any user-persisted connection that was shadowed in the UI by a runtime environment variable
		for (ForwardingConnection existing : existingPersisted) {
			String url = normalizeForwardingUrl(existing.getUrl());
			if (url != null && runtimeByUrl.containsKey(url) && !persistedByUrl.containsKey(url)) {
				persistedByUrl.put(url, existing);
			}
		}
		this.managedForwardingActivity = Map.copyOf(activity);
		this.forwardingDestinationsJson = writeForwardingConnectionsJson(new ArrayList<>(persistedByUrl.values()));
		clearLegacyForwardingConnections();
	}

	private void setFeatureSwitches(LinkedHashMap<String, Boolean> switches) {
		this.featureSwitchJson = writeFeatureSwitchJson(switches);
		this.featureSwitches = toLegacyFeatureSwitchString(switches);
	}

	public void setIgnoreCaching(boolean ignoreCaching) {
		FileServlet.setIgnoreCaching(ignoreCaching);
	}

	public void setIpAccessList(String ipAccessList) {
		this.ipAccessList = ipAccessList;
	}

	public void setIpDisplayList(String ipDisplayList) {
		this.ipDisplayList = ipDisplayList;
	}

	public void setLocalTemplatesOnly(boolean localTemplatesOnly) {
		this.localTemplatesOnly = localTemplatesOnly;
	}

	public void setLocalZipBlob(byte[] localContent) {
		if (this.clearZip) {
			this.localOverride = null;
			this.clearZip = false;
		} else if (localContent != null) {
			logger.debug("setting {}", localContent.length);
			this.localOverride = BlobProxy.generateProxy(localContent);
		} else {
			this.localOverride = null;
		}
	}

	/**
	 * Get the raw bytes from the Blob, handling both in-memory BlobProxy
	 * and DB-loaded Blobs. Used before merge to preserve BLOB data.
	 * 
	 * @return the bytes from localOverride, or null if not set or unreadable
	 */
	@JsonIgnore
	public byte[] getLocalZipBlobBytes() {
		if (this.clearZip) {
			return null;
		}
		// If localOverride is null on this object, check if there's data in DB
		// (could happen if object was deserialized or field wasn't loaded)
		if (this.localOverride == null) {
			if (this.id == null) {
				return null;
			}
			// Try fetching from database in case blob exists there
			return JPAService.runInTransaction(em -> {
				try {
					Config dbConfig = em.find(Config.class, this.id);
					if (dbConfig != null && dbConfig.localOverride != null) {
						return dbConfig.localOverride.getBytes(1, (int) dbConfig.localOverride.length());
					}
					return null;
				} catch (Exception ex) {
					logger.debug("Could not read BLOB from DB: {}", ex.getMessage());
					return null;
				}
			});
		}
		// First try reading directly (works for fresh BlobProxy)
		try {
			return this.localOverride.getBytes(1, (int) this.localOverride.length());
		} catch (Exception e) {
			// If direct read fails (DB blob, consumed stream), fetch from database
			logger.debug("Direct BLOB read failed, fetching from DB: {}", e.getMessage());
			return JPAService.runInTransaction(em -> {
				try {
					Config dbConfig = em.find(Config.class, this.id);
					if (dbConfig != null && dbConfig.localOverride != null) {
						return dbConfig.localOverride.getBytes(1, (int) dbConfig.localOverride.length());
					}
					return null;
				} catch (Exception ex) {
					logger.debug("Could not read BLOB from DB: {}", ex.getMessage());
					return null;
				}
			});
		}
	}

	/**
	 * Clear the in-memory Blob reference. Used before merge to avoid
	 * "unable to merge BLOB data" errors.
	 */
	public void clearLocalOverride() {
		this.localOverride = null;
	}

	public void setMqttConfig(IConfig mqttConfig) {
		this.mqttConfig = mqttConfig;
	}

	public void setMqttInternal(boolean mqttInternal) {
		this.mqttInternal = mqttInternal;
	}

	public void setMqttInternal(Boolean mqttInternal) {
		this.mqttInternal = mqttInternal;
	}

	public void setMqttPassword(String mqttPassword) {
		this.mqttPassword = mqttPassword;
	}

	public void setMqttPasswordForField(String mqttPassword) {
		// logger.debug("setMqttPasswordForField with {}", mqttPassword);
		if (mqttPassword != null && mqttPassword.length() != 64 && mqttPassword != FAKE_PIN) {
			this.setMqttPassword(PinHashes.hash(mqttPassword));
		} else if (mqttPassword == null || mqttPassword.isBlank()) {
			logger.debug("empty mqttPassword {}", mqttPassword);
			this.setMqttPassword(null);
		}
	}

	public void setMqttPort(String mqttPort) {
		this.mqttPort = mqttPort;
	}

	public void setMqttUserName(String mqttUserName) {
		this.mqttUserName = mqttUserName;
	}

	public void setPin(String pin) {
		// logger.debug("setting pin {}",pin);
		this.pin = pin;
	}

	public void setPinForField(String pin) {
		// logger.debug("displayPin setter called with {}", displayPin);
		if (pin != null && pin.length() != 64 && pin != FAKE_PIN) {
			this.setPin(PinHashes.hash(pin));
		} else if (pin == null || pin.isBlank()) {
			this.setPin(null);
		}
	}

	public void setPublicResultsURL(String publicResultsURL) {
		if (publicResultsURL != null && !publicResultsURL.startsWith("http") && !publicResultsURL.startsWith("ws")) {
			this.publicResultsURL = "https://"+publicResultsURL;
		} else {
			this.publicResultsURL = publicResultsURL;
		}
	}

	public void setSkipReading(boolean b) {
		this.skipReading = b;
	}

	public void setStylesDirectory(String sd) {
		// styles directory is stored with a leading "css/"
		if (sd == null || sd.isBlank()) {
			this.stylesDirectory = "css/nogrid";
		} else {
			String trimmed = sd.trim();
			this.stylesDirectory = trimmed.startsWith("css/") ? trimmed : "css/" + trimmed;
		}
		// this routine is called when reloading an export, during
		// the process of recreating the config. Therefore we don't
		// know where the override directory is (it can come from the
		// database).
	}

	public void setTimeZone(TimeZone timeZone) {
		if (timeZone == null) {
			this.timeZoneId = null;
		} else {
			this.timeZoneId = timeZone.getID();
		}
	}

	public void setUpdatekey(String updatekey) {
		this.updatekey = updatekey;
	}

	public void setVideoDataKey(String videoDataKey) {
		this.videoDataKey = videoDataKey;
	}

	public void setVideoDataURL(String videoDataURL) {
		this.videoDataURL = videoDataURL;
	}

	public void setVideoStylesDirectory(String videoStylesDirectory) {
		this.videoStylesDirectory = videoStylesDirectory == null || videoStylesDirectory.isBlank()
		        ? null
		        : videoStylesDirectory.trim();
	}

	private boolean isPredefinedStyle(String param) {
		// check for a directory under css
		URL predefined = this.getClass().getResource("/css/"+param);
		//logger.debug("checking for predefined : {} {}",predefined, LoggerUtils.stackTrace());
		//return param.contentEquals("grid") || param.contentEquals("nogrid") || param.contentEquals("transparent");
		return predefined != null;
	}

	/**
	 * @param salt the salt to set
	 */
	private void setSalt(String salt) {
		this.salt = salt;
		logger.debug("setting salt to {}", this.salt);
	}

	public String getVideoColorOverrides() {
		return videoColorOverrides;
	}

	public void setVideoColorOverrides(String videoColorOverrides) {
		this.videoColorOverrides = videoColorOverrides;
	}

	public Boolean getEnableColorOverrides() {
		return Boolean.TRUE.equals(this.enableColorOverrides);
	}

	public void setEnableColorOverrides(Boolean enableColorOverrides) {
		this.enableColorOverrides = enableColorOverrides;
	}

	public String getPublicStylesDirectory() {
		return publicStylesDirectory;
	}

	public void setPublicStylesDirectory(String publicStylesDirectory) {
		this.publicStylesDirectory = publicStylesDirectory == null || publicStylesDirectory.isBlank()
		        ? null
		        : publicStylesDirectory.trim();
	}

	public String getAppVersion() {
		return appVersion;
	}

	public void setAppVersion(String appVersion) {
		this.appVersion = appVersion;
	}

}
