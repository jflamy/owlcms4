/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.BindException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.ParseException;
import java.time.Instant;
// ...existing imports...
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import java.util.TimeZone;

// removed commons-beanutils dependency: conversions handled explicitly when needed
import org.slf4j.LoggerFactory;
import org.slf4j.bridge.SLF4JBridgeHandler;

import app.owlcms.access.AccessStartup;
import app.owlcms.access.IwfComplianceCheck;
import app.owlcms.access.AccountTokens;
import app.owlcms.audit.ApplicationAudit;
import app.owlcms.audit.AuditIntegrity;
import app.owlcms.audit.AuditLog;
import app.owlcms.audit.AuditContext;
import app.owlcms.audit.AuditOrigin;
import app.owlcms.audit.ExportSignature;
import app.owlcms.utils.BrowserUtils;
import app.owlcms.apputils.LogbackConfigReloader;
import app.owlcms.data.agegroup.AgeGroup;
import app.owlcms.data.agegroup.AgeGroupRepository;
import app.owlcms.data.agegroup.Championship;
import app.owlcms.data.agegroup.ChampionshipRepository;
import app.owlcms.data.agegroup.ChampionshipType;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.CategoryRepository;
import app.owlcms.data.competition.Competition;
import app.owlcms.data.competition.CompetitionRepository;
import app.owlcms.data.config.Config;
import app.owlcms.data.config.ConfigRepository;
import app.owlcms.data.access.RememberedLoginRepository;
import app.owlcms.data.export.FormatDetector;
import app.owlcms.data.export.StartupImportSource;
import app.owlcms.data.jpa.BenchmarkData;
import app.owlcms.data.jpa.BirthDateTextMigration;
import app.owlcms.data.jpa.DemoData;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.data.jpa.LocalDateTextMigration;
import app.owlcms.data.jpa.LocalDateTimeTextMigration;
import app.owlcms.data.jpa.ProdData;
import app.owlcms.data.platform.PlatformRepository;
import app.owlcms.data.records.RecordDefinitionReader;
import app.owlcms.i18n.Translator;
import app.owlcms.init.InitialData;
import app.owlcms.init.OwlcmsFactory;
import app.owlcms.init.OwlcmsSession;
import app.owlcms.init.OwlcmsSessionThreadLocal;
import app.owlcms.jetty.EmbeddedJetty;
import app.owlcms.monitors.ForwarderSetup;
import app.owlcms.monitors.MQTTMonitor;
import app.owlcms.monitors.ResourceMonitor;
import app.owlcms.servlet.MqttWebSocketProxyEndpoint;
import app.owlcms.utils.LoggerUtils;
import app.owlcms.utils.MdnsResponder;
import app.owlcms.utils.ResourceWalker;
import app.owlcms.utils.StartupUtils;
import ch.qos.logback.classic.Logger;
import io.moquette.broker.Server;
import io.moquette.broker.config.IConfig;
import io.moquette.broker.config.MemoryConfig;
import io.moquette.interception.InterceptHandler;
import app.owlcms.monitors.MQTTInterceptHandlers;
import sun.misc.Signal;

/**
 * Main class for launching owlcms using an embedded jetty server. Also start an
 * embedded MQTT moquette server
 *
 * @author Jean-François Lamy
 */
public class Main {

    // MQTT intercept handlers moved to app.owlcms.monitors.MQTTInterceptHandlers

    /** Set by the SIGTERM/SIGINT handler so shutdown hooks can exit 0. */
    private static volatile boolean intentionalSignalReceived = false;

    private static final String WRAPPER_PID_ENV = "OWLCMS_WRAPPER_PID";
    /** Set by MainWrapper: the file to create once startup has completed, so that it can tell that a restart worked. */
    static final String WRAPPER_STARTED_FILE_ENV = "OWLCMS_WRAPPER_STARTED_FILE";

    public static void prepareForExit() {
		prepareForExit("shutdown");
	}

    /**
     * Records the stop and closes the inputs that reconnect or poll. Each step runs even if an earlier one failed: the
     * callers exit right after, and a failure here must never prevent the exit and its shutdown hook.
     */
    public static void prepareForExit(String reason) {
        runShutdownStep("record the stop", () -> ApplicationAudit.stopping(reason));
        runShutdownStep("disable MQTT reconnection", MQTTMonitor::disableReconnectForAll);
        runShutdownStep("stop the resource monitor", ResourceMonitor::stop);
        runShutdownStep("stop mDNS", MdnsResponder::stop);
    }

    /** @return true if the step completed; a failure is logged and does not stop the following steps */
    private static boolean runShutdownStep(String step, Runnable action) {
        try {
            action.run();
            return true;
        } catch (RuntimeException e) {
            logger.error("Shutdown step failed: {}", step, e);
            return false;
        }
    }

    /** @return true if the JVM is shutting down because of an external signal (SIGTERM/SIGINT). */
    public static boolean isIntentionalSignalReceived() {
        return intentionalSignalReceived;
    }

    /** @return true if this run loaded the export named by OWLCMS_LOADJSON */
    public static boolean isStartupImportLoaded() {
        return startupImportLoaded;
    }

    private static void exitWhenWrapperExits() {
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            return;
        }

        String wrapperPid = System.getenv(WRAPPER_PID_ENV);
        if (wrapperPid == null || wrapperPid.isBlank()) {
            return;
        }

        try {
            long pid = Long.parseLong(wrapperPid);
            ProcessHandle.of(pid).ifPresentOrElse(
                    wrapper -> {
                        logger.info("Exiting when wrapper PID {} exits", pid);
                        wrapper.onExit().thenRun(() -> {
                            logger./**/warn("Wrapper PID {} exited; shutting down", pid);
                            prepareForExit();
                            System.exit(0);
                        });
                    },
                    () -> {
                        logger./**/warn("Wrapper PID {} already exited; shutting down", pid);
                        prepareForExit();
                        System.exit(0);
                    });
        } catch (NumberFormatException e) {
            logger./**/warn("Invalid {} value: {}", WRAPPER_PID_ENV, wrapperPid);
        }
    }

    private final static Logger logger = (Logger) LoggerFactory.getLogger(Main.class);
    protected static boolean demoData;
    protected static boolean demoMode;
    protected static boolean masters;
    protected static boolean memoryMode;
    protected static String productionMode;
    protected static boolean resetMode;
    protected static Integer serverPort;
    protected static boolean smallData;
    /** Exit code when the export named by OWLCMS_LOADJSON cannot be loaded (sysexits EX_CONFIG). Diagnostic only. */
    public static final int EXIT_STARTUP_IMPORT_FAILED = 78;
    /**
     * Exit code of a restart request after a successful OWLCMS_LOADJSON startup load (sysexits EX_TEMPFAIL): the
     * launcher restarts without OWLCMS_LOADJSON, so the restart keeps the current database instead of loading the file
     * again. Without a startup load, restarts use exit code 1.
     */
    public static final int EXIT_RESTART_WITHOUT_STARTUP_IMPORT = 75;
    private static InitialData initialData;
    /** OWLCMS_LOADJSON is honored once per JVM: an in-process restart must not replace the competition again. */
    private static boolean startupImportAttempted;
    private static volatile boolean startupImportLoaded;
    private static volatile long startupStartedNanos;
    private static volatile long startupDurationMillis;
    /** Startup time; makes internal MQTT client ids unique. Not a secret: client ids appear in logs. */
    public static String mqttStartup;
    /** Random password used by OWLCMS's own connections to its internal MQTT broker. */
    public static volatile String mqttInternalSecret;
    private static volatile Server mqttBroker;
    /** Total time allowed at shutdown for owlcms's own MQTT clients to disconnect from the broker. */
    private static final long MQTT_DISCONNECT_WAIT_MS = 2000;
    private static volatile boolean mqttPortInUse;

    public static EmbeddedJetty doRun() {
        startMdns();
        EmbeddedJetty embeddedJetty = new EmbeddedJetty(null, "owlcms")
                .setStartLogger(logger)
                // initStartup runs both phases, so that OWLCMS_LOADJSON can replace the competition in a single pass
                .setInitConfig(Main::initStartup)
                .setInitData(() -> {
                });
        Thread server = new Thread(() -> {
            try {
                embeddedJetty.run(serverPort, "/");
            } catch (Exception e) {
                logger.error("cannot start server {}\\n{}", e, LoggerUtils.stackTrace(e));
                embeddedJetty.stop("OWLCMS initialization failed");
            }
        });
        server.start();
        return embeddedJetty;
    }

    public static Logger getStartupLogger() {
        String name = Main.class.getName() + ".startup";
        return (Logger) LoggerFactory.getLogger(name);
    }

    public static void initConfig() {
        JPAService.init(memoryMode, resetMode);
        completeConfig();
    }

    /**
     * Startup entry point, called once the server is listening. Loads the export named by OWLCMS_LOADJSON, if any,
     * otherwise initializes normally.
     */
    public static void initStartup() {
        Optional<Path> source = Optional.empty();
        if (!startupImportAttempted) {
            startupImportAttempted = true;
            try {
                source = StartupImportSource.resolve();
            } catch (RuntimeException e) {
                failStartupImport(null, e);
                return;
            }
        }
        if (source.isPresent()) {
            initFromImport(source.get());
        } else {
            initConfig();
            initData();
        }
    }

    /**
     * Replaces the competition with the export, then completes startup once on the imported data. The database is
     * recreated, and the configuration steps that read it (audit integrity, access control) run after the import so
     * that they see the imported settings.
     */
    private static void initFromImport(Path source) {
        String name = source.getFileName().toString();
        StartupUtils.getStartupLogger().info("Loading {}.", name);
        try {
            JPAService.init(memoryMode, true);
            // the import replaces this default Config row; translation and resource lookups need one to exist
            Config.initConfig();
            OwlcmsSession startupSession = new OwlcmsSession();
            OwlcmsSessionThreadLocal.set(startupSession);
            Gender.initPublicGenderCodeMapString(Locale.ENGLISH);

            byte[] json;
            try (InputStream in = Files.newInputStream(source)) {
                json = FormatDetector.readJsonBytes(in);
            }
            ExportSignature.Result signature = ExportSignature.verify(json);
            logger.info("Importing {} ({} bytes of JSON, sha256 {}, signature {})", source.toAbsolutePath(),
                    json.length, signature.sha256(), signature.status());
            FormatDetector.importData(new ByteArrayInputStream(json));

            // the session locale takes precedence over the forced locale; threads started from here inherit this session
            Locale importedLocale = Config.getCurrent().getDefaultLocale();
            startupSession.setLocale(importedLocale != null ? importedLocale : Locale.ENGLISH);

            completeConfig();
            ApplicationAudit.startupImport(name, signature,
                    ExportSignature.match(signature, AuditIntegrity.current().signingKey()));
            startupImportLoaded = true;
            initData();
        } catch (Throwable e) {
            failStartupImport(source, e);
        }
    }

    /** One attempt only: report the cause and stop. Never serve partial data, never fall back to an empty competition. */
    private static void failStartupImport(Path source, Throwable cause) {
        String shown = source != null ? source.toString() : StartupUtils.getStringParam("loadJson");
        logger.error("Cannot start: loading {} failed", shown, cause);
        StartupUtils.getStartupLogger().error("Loading {} failed: {}", shown, LoggerUtils.exceptionMessage(cause));
        System.exit(EXIT_STARTUP_IMPORT_FAILED);
    }

    /** The configuration steps that need the database, shared by normal and import startup. */
    private static void completeConfig() {
        // check for database override of resource files
        Config.initConfig();
        // Migrate legacy SQL DATE and TIMESTAMP columns to ISO-8601 text before loading entities
        JPAService.runInTransaction(em -> {
            LocalDateTextMigration.migrate(em);
            LocalDateTimeTextMigration.migrate(em);
            return null;
        });
        RememberedLoginRepository.deleteExpired(Instant.now());
        Config.protectForwardingKeysAtStartup();
        ResourceMonitor.start();
        AccessStartup.run();
        // version 69 added the Competition save stamp; a stored row without one comes from an older database
        List<Competition> competitions = CompetitionRepository.findAll();
        if (!competitions.isEmpty() && competitions.get(0).getLastSavedAt() == null) {
            logger.info("database older than version 69: setting jury size to 0 and video replays off");
            CompetitionRepository.apply(c -> {
                c.setJurySize(0);
                c.setVideoPlaybackTechnology(false);
            }, AuditOrigin.system("version 69 upgrade"));
        }
        IwfComplianceCheck.reportAtStartup();

        JPAService.runInTransaction(em -> {
            BirthDateTextMigration.migrate(em);
            return null;
        });
    }

    /**
     * This method is actually called from EmbeddedJetty immediately after starting
     * the server
     */
    public static void initData() {
        StartupUtils.getStartupLogger().info("Loading competition data.");
        // Set up a default OwlcmsSession in ThreadLocal for startup initialization.
        // Startup translations have no UI: they use the database default language (Translator.getLocale()).
        OwlcmsSession defaultSession = new OwlcmsSession();
        
        // Vaadin configs
        System.setProperty("vaadin.i18n.provider", Translator.class.getName());

        long now = System.currentTimeMillis();

        // read locale from database and override if needed
        Locale l = overrideDisplayLanguage();
        OwlcmsSessionThreadLocal.set(defaultSession);
        
        // before injectData as it may create/migrate categories
        Gender.initPublicGenderCodeMapString(l != null ? l : Locale.ENGLISH);
        injectData(initialData, l);
        AccessStartup.initializeRoleAccountsAfterDataLoad();
		Championship.recomputeParticipantCounts();

        StartupUtils.getStartupLogger().info("Initializing scoring.");
        Competition.recomputeAllAthleteRanks();
        overrideTimeZone();
        logger.info("Initialized data ({} ms)", System.currentTimeMillis() - now);

        StartupUtils.getStartupLogger().info("Initializing Refereeing Devices.");
        startMQTT();
        // initialization, don't push out to browsers
        OwlcmsFactory.initDefaultFOP();

        StartupUtils.getStartupLogger().info("Initializing Event Broadcasting.");
        sendStartupDatabaseToWebSocketTrackers();
        StartupUtils.getStartupLogger().info("OWLCMS Ready.");
		ApplicationAudit.started();

        signalDatabaseReady();
    }

    public static void injectSuppliers() {
        // app config injection
        ResourceWalker.setLocalZipBlobSupplier(() -> Config.getCurrent().getLocalZipBlob());
    }

    /**
     * The main method.
     *
     * Start a web server and do all the required initializations for the
    * application, which runs until stopped.
     *
     * @param args the arguments
     * @throws Exception the exception
     */
    public static void main(String... args) throws Exception {
        startupStartedNanos = System.nanoTime();
        // Install signal handlers early so the shutdown hook can distinguish
        // an intentional external stop from a crash and exit 0 for Docker/systemd.
        for (String sigName : new String[] { "TERM", "INT" }) {
            try {
                Signal.handle(new Signal(sigName), sig -> {
                    intentionalSignalReceived = true;
                    prepareForExit();
                    logger.info("Received SIG{} — flagging intentional shutdown", sig.getName());
                    System.exit(0);
                });
            } catch (IllegalArgumentException e) {
                logger.debug("SIG{} handler not available: {}", sigName, e.getMessage());
            }
        }

        exitWhenWrapperExits();

        init();
        doRun();
    }

    /** Announces the LAN name configured by OWLCMS_MDNS independently of the database. */
    public static void startMdns() {
        if (!JPAService.isLocalDbConfigured(memoryMode)) {
            return;
        }
        // fly.io sets FLY_APP_NAME; its private network has no multicast, so a .local name is unreachable
        if (System.getenv("FLY_APP_NAME") != null) {
            logger.info("mDNS skipped on fly.io");
            return;
        }
        String mdnsName = System.getenv("OWLCMS_MDNS");
        if (mdnsName == null) {
            mdnsName = "owlcms";
        } else {
            mdnsName = mdnsName.trim();
            if (mdnsName.isEmpty() || "false".equalsIgnoreCase(mdnsName) || "off".equalsIgnoreCase(mdnsName)) {
                logger.info("mDNS disabled by OWLCMS_MDNS");
                return;
            }
        }
        MdnsResponder.start(mdnsName, StartupUtils.getServerPort());
    }

    public static void startMQTT() {
        Config conf = Config.getCurrent();
        Boolean mqttInternal = conf.getMqttInternal();
        if (mqttInternal == null) {
            conf = ConfigRepository.apply(c -> c.setMqttInternal(true), AuditOrigin.system("startup"));
        } else {
            if (!mqttInternal) {
                logger.info("MQTT server disabled using database configuration");
                return;
            }
        }

        mqttStartup = Long.toString(System.currentTimeMillis());
        mqttInternalSecret = AccountTokens.newValue();
        final IConfig mqttConfig = new MemoryConfig(new Properties());
        Config.getCurrent().setMqttConfig(mqttConfig);
        // anonymous clients are rejected by MQTTInterceptHandlers.ConnectionListener, using current settings
        mqttConfig.setProperty(IConfig.ALLOW_ANONYMOUS_PROPERTY_NAME, Boolean.TRUE.toString());
        mqttConfig.setProperty(IConfig.AUTHENTICATOR_CLASS_NAME, "app.owlcms.init.MoquetteAuthenticator");
        mqttConfig.setProperty(IConfig.AUTHORIZATOR_CLASS_NAME, "app.owlcms.init.MoquetteAuthorizatorPolicy");
        mqttConfig.setProperty(IConfig.PORT_PROPERTY_NAME, Config.getCurrent().getParamMqttPort());
        mqttConfig.setProperty(IConfig.BUFFER_FLUSH_MS_PROPERTY_NAME, Integer.toString(0));
        mqttConfig.setProperty(IConfig.PERSISTENCE_ENABLED_PROPERTY_NAME, Boolean.FALSE.toString());
        // this should be in memory, but the DATA_PATH_PROPERTY_NAME does not work with
        // a virtual file system
        mqttConfig.setProperty(IConfig.DATA_PATH_PROPERTY_NAME, "mqttData");
        new File(mqttConfig.getProperty(IConfig.DATA_PATH_PROPERTY_NAME)).mkdirs();

        // WebSocket support (MQTT over WebSocket)
        // Read optional websocket port/path from config or environment
        String wsPort = Config.getCurrent().getParamMqttWsPort();
        String wsPath = MqttWebSocketProxyEndpoint.MQTT;
        mqttConfig.setProperty(IConfig.WEB_SOCKET_PORT_PROPERTY_NAME, wsPort);
        mqttConfig.setProperty(IConfig.WEB_SOCKET_PATH_PROPERTY_NAME, wsPath);
        logger.info("Configuring MQTT websocket on port {} path {}", wsPort, wsPath);

        if (Config.getCurrent().getParamMqttServer() != null && !Config.getCurrent().getParamMqttServer().isBlank()) {
            logger.info("MQTT Server overridden by environment or system parameter, not starting embedded MQTT");
            return;
        }
        if (!Config.getCurrent().getParamMqttInternal()) {
            logger.info("Internal MQTT server not enabled, skipping");
            return;
        }

        String userNameParam = StartupUtils.getStringParam("mqttUserName");
        String dbUserName = Config.getCurrent().getMqttUserName();
        if (userNameParam != null && userNameParam.isBlank() && dbUserName != null && !dbUserName.isBlank()) {
            logger./**/warn("empty OWLCMS_MQTTUSERNAME or mqttUserName parameter: the MQTT user name and password in the database are ignored, all MQTT clients are accepted");
        }

        final Server broker = new Server();
        List<InterceptHandler> userHandlers = new java.util.ArrayList<>();
        userHandlers.add(new MQTTInterceptHandlers.PublisherListener());
        userHandlers.add(new MQTTInterceptHandlers.ConnectionListener());
        userHandlers.add(new MQTTInterceptHandlers.SubscribeListener());

        try {
            long now = System.currentTimeMillis();
            logger.info("starting MQTT broker.");
            broker.startServer(mqttConfig, userHandlers);
            mqttBroker = broker;
            logger.info("started MQTT broker ({} ms).", System.currentTimeMillis() - now);
        } catch (Exception e) {
            if (isBindFailure(e)) {
                mqttPortInUse = true;
                try {
                    // 1883 stays bound if only the WebSocket port collided
                    broker.stopServer();
                } catch (Exception stopException) {
                    logger.debug("could not stop partially started MQTT broker: {}", stopException.getMessage());
                }
                logger./**/warn("MQTT port {} or {} already in use (another server running?), MQTT disabled",
                        Config.getCurrent().getParamMqttPort(), wsPort);
                return;
            }
            logger.error("could not start server", e.toString(), e.getCause());
        }
    }

    private static boolean isBindFailure(Throwable t) {
        for (Throwable cur = t; cur != null; cur = cur.getCause()) {
            if (cur instanceof BindException) {
                return true;
            }
        }
        return false;
    }

    /** @return true if the embedded MQTT broker could not start because its port was taken. */
    public static boolean isMqttPortInUse() {
        return mqttPortInUse;
    }

    public static Server getMqttBroker() {
        return mqttBroker;
    }

    private static void clearMqttBroker(Server broker) {
        if (mqttBroker == broker) {
            mqttBroker = null;
        }
    }

    public static void stopMQTT() {
        prepareForExit();
        stopBroker();
    }

    private static void stopBroker() {
        Server broker = mqttBroker;
        if (broker != null) {
            logger.info("Stopping broker");
            clearMqttBroker(broker);
            broker.stopServer();
            logger.info("Broker stopped");
        }
    }

    /**
     * The only shutdown hook. Shutdown hooks run concurrently, so the steps are kept in one hook, in order: the inputs
     * close first (web pages, then MQTT devices), then the audit log is sealed and finalized, and only then may the
     * process be halted. Each step runs even if an earlier one failed, and the audit log is always finalized last.
     * <p>
     * The web server stops first because it must stop answering at once: the broker takes seconds to stop, and a
     * server that still answers while its other services are gone sends error pages to browsers, which then stop
     * waiting for the restart (in development, the front-end server is gone as soon as the stop is signalled).
     */
    private static void shutdown() {
        try {
            runShutdownStep("prepare for exit", Main::prepareForExit);
            runShutdownStep("stop the web server", EmbeddedJetty::stopForShutdown);
            runShutdownStep("disconnect the MQTT clients", () -> MQTTMonitor.disconnectForAll(MQTT_DISCONNECT_WAIT_MS));
            runShutdownStep("stop the MQTT broker", Main::stopBroker);
        } finally {
            finishAuditLog();
        }
        if (isIntentionalSignalReceived()) {
            // Force exit 0 so Docker on-failure and other supervisors treat SIGTERM/SIGINT as an intentional stop
            // rather than a crash.
            getStartupLogger().info("Intentional signal received — exiting with code 0");
            Runtime.getRuntime().halt(0);
        }
    }

    /**
     * A failed finalization is reported where the operator sees it. The exit status is left alone: the stop was
     * intentional, and a launcher must not restart owlcms because its audit log could not be finalized.
     */
    private static void finishAuditLog() {
        try {
            AuditLog.finish();
        } catch (IOException | RuntimeException e) {
            logger.error("Audit log finalization failed", e);
            getStartupLogger().error("Audit log NOT finalized: the records after the last seal are not validated ({})",
                    LoggerUtils.exceptionMessage(e));
        }
    }

    /**
     * Prepare owlcms
     *
     * Reads configuration options, injects data, initializes singletons and
     * configurations. The embedded web server can then be started.
     *
     * Sample command line to run on port 80 and in demo mode (automatically
     * generated fake data, in-memory database)
     *
     * <code><pre>java -D"server.port"=80 -DdemoMode=true -jar owlcms-4.0.1-SNAPSHOT.jar app.owlcms.Main</pre></code>
     *
     * @return the server port on which we want to run
     * @throws IOException
     * @throws ParseException
     */
    protected static void init() throws IOException, ParseException {
        // Configure logging -- must take place before anything else
        // Redirect java.util.logging logs to SLF4J
        SLF4JBridgeHandler.removeHandlersForRootLogger();
        SLF4JBridgeHandler.install();
        // disable poixml warning
        StartupUtils.disableWarning();

        // needed otherwise history.replace does not work correctly in Vaadin 24
        System.setProperty("vaadin.react.enable", "false");

        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                System.out.println("Caught " + e);
                e.printStackTrace();
            }
        });

        // read command-line and environment variable parameters
        parseConfig();
        StartupUtils.setServerPort(serverPort);
        StartupUtils.logStart("owlcms", serverPort);

        // auditing starts before anything that could be audited; its key does not come from the database
        AuditIntegrity.start();
        Runtime.getRuntime().addShutdownHook(new Thread(Main::shutdown, "OwlcmsShutdown"));

        // message about log locations.
        Path logPath = Path.of("logs", "owlcms.log");
        if (Files.exists(logPath)) {
            logger.info("Detailed log location: {}", logPath.toAbsolutePath());
        }

        // technical initializations
        // commons-beanutils removed: explicitly parse dates where needed

        // dependency injection
        injectSuppliers();
    }

    protected static void tearDown() {
        JPAService.close();
    }

    private static void injectData(InitialData data,
            Locale locale) {
        InitialData selectedData = data;
        AuditContext.suppressed(() -> doInjectData(selectedData, locale));
    }

    private static void doInjectData(InitialData data,
            Locale locale) {
        Locale l = (locale == null ? Locale.ENGLISH : locale);
        EnumSet<ChampionshipType> ageDivisions = masters ? EnumSet.of(
                ChampionshipType.MASTERS,
                ChampionshipType.U) : null;
        try {
            Translator.setForcedLocale(l);
            // if a reset was required (e.g. for demonstrations, or to reinitialize, this
            // has been handled beforehand by Hibernate when opening the database.
            List<Competition> allCompetitions = CompetitionRepository.findAll();
            if (data == InitialData.LEAVE_AS_IS && allCompetitions.isEmpty()) {
                // overide - we cannot leave the database empty
                data = InitialData.EMPTY_COMPETITION;
            }

            if (allCompetitions.isEmpty()) {
                logger.info("injecting initial data {}", data);
                switch (data) {
                    case EMPTY_COMPETITION:
                        ProdData.insertInitialData(0);
                        break;
                    case LARGEGROUP_DEMO:
                        DemoData.insertInitialData(14, ageDivisions);
                        break;
                    case LEAVE_AS_IS:
                        break;
                    case SINGLE_ATHLETE_GROUPS:
                        DemoData.insertInitialData(1, ageDivisions);
                        break;
                    case BENCHMARK:
                        BenchmarkData.insertInitialData(
                                EnumSet.of(ChampionshipType.U, ChampionshipType.MASTERS));
                        break;
                }
            } else {
                // migrations and other changes
                logger.info("Database not empty: {}", allCompetitions.get(0).getCompetitionName());
                StartupUtils.getStartupLogger().info("Performing integrity checks.");
                CategoryRepository.fixCategories();
                AthleteRepository.removeBrokenParticipationsAndCategories();
                
                List<AgeGroup> ags = AgeGroupRepository.findAll();
                if (ags.isEmpty()) {
                    logger.info("Creating age groups and categories");
                    JPAService.runInTransaction(em -> {
                        AgeGroupRepository.insertAgeGroups(em, null);
                        return null;
                    });
                }
                ChampionshipRepository.reconcileFromAgeGroups();
                AgeGroupRepository.validateCategoriesConsistency();
                List<Config> configs = ConfigRepository.findAll();
                if (configs.isEmpty()) {
                    logger.debug("adding config object");
                    ConfigRepository.create(new Config(), AuditOrigin.system("startup"));
                }

                List<Category> nullCodeCategories = CategoryRepository.findNullCodes();
                if (!nullCodeCategories.isEmpty()) {
                    logger.debug("updating category codes", nullCodeCategories);
                    CategoryRepository.fixNullCodes(nullCodeCategories);
                }



                PlatformRepository.checkPlatforms();
            }
            new RecordDefinitionReader().loadRecords();
        } finally {
            Translator.setForcedLocale(locale);
        }
    }

    private static Locale overrideDisplayLanguage() {
        // read override value from database, if it was previously created.
        Locale l = null;
        try {
            l = Config.getCurrent().getDefaultLocale();
            //logger.debug("Config.getCurrent().getDefaultLocale() returned {} {}", l, LoggerUtils.whereFrom());
        } catch (Exception e) {
        }

        // check OWLCMS_LOCALE, then -Dlocale, then LOCALE
        String localeEnvStr = StartupUtils.getStringParam("locale");
        if (localeEnvStr != null) {
            l = Translator.createLocale(localeEnvStr);
        } else {
            localeEnvStr = System.getenv("LOCALE");
            if (localeEnvStr != null) {
                l = Translator.createLocale(localeEnvStr);
            }
        }

        Translator.setForcedLocale(l);
        if (l != null) {
            logger.info("forcing display language to {}", l);
        } else {
            logger.info("using per-session browser language", l);
        }
        return l;
    }

    private static void overrideTimeZone() {
        // read override value from database, if it was previously created.
        TimeZone tz = null;
        tz = Config.getCurrent().getTimeZone();
        if (tz != null) {
            TimeZone.setDefault(tz);
        }
    }

    /**
     * The HTTP port: under a Kubernetes service (LoadBalancer or ingress, which does the mapping) the default 8080,
     * otherwise {@code OWLCMS_PORT} or {@code -Dport} (Heroku assigns the port at run time), 8080 by default. Also used by
     * MainWrapper, which has the same environment and VM options, to reach the owlcms it launched.
     */
    static int configuredServerPort() {
        if (StartupUtils.getStringParam("service_port") != null) {
            return 8080;
        }
        return StartupUtils.getIntegerParam("port", 8080);
    }

    /**
     * get configuration from environment variables and if not found, from system
     * properties.
     */
    private static void parseConfig() {
        serverPort = configuredServerPort();

        StartupUtils.setServerPort(serverPort);

        // drop the schema first
        memoryMode = StartupUtils.getBooleanParam("memoryMode");
        resetMode = StartupUtils.getBooleanParam("resetMode") || demoMode || memoryMode;

        String initialDataString = StartupUtils.getStringParam("initialData");
        try {
            initialData = InitialData.valueOf(initialDataString.toUpperCase());
        } catch (Exception e) {
            // no initial data setting, infer from legacy options
            if (!resetMode) {
                initialData = InitialData.LEAVE_AS_IS;
            } else if (demoMode || demoData) {
                initialData = InitialData.LARGEGROUP_DEMO;
            } else if (smallData) {
                initialData = InitialData.SINGLE_ATHLETE_GROUPS;
            } else {
                initialData = InitialData.EMPTY_COMPETITION;
                if (initialDataString != null) {
                    logger.error("unrecognized OWLCMS_INITIALDATA value: {}, defaulting to {}", initialDataString,
                            initialData);
                }
            }
        }

        masters = StartupUtils.getBooleanParam("masters");
    }

    private static void sendStartupDatabaseToWebSocketTrackers() {
        try {
            logger.info("Sending startup data to WebSocket trackers");
            ForwarderSetup.registerStartupDataCallbacks();
        } catch (Exception e) {
            logger.error("Error sending startup messages to WebSocket trackers: {} {}", 
                    LoggerUtils.exceptionMessage(e), LoggerUtils.stackTrace(e));
        }
    }

    private static void signalDatabaseReady() {
        try {
            logger.info("Database ready, unlatching browser requests.");
            OwlcmsFactory.countDownLatch();
            long startedNanos = startupStartedNanos;
            if (startedNanos != 0) {
                startupDurationMillis = Math.max(1L, (System.nanoTime() - startedNanos) / 1_000_000L);
            }
            reportStartedToWrapper();
            // Start browser now that the database is ready
            String serverURL = String.format("http://localhost:%d/", serverPort);
			BrowserUtils.startBrowserIfAppropriate(serverURL);
		} catch (InterruptedException e) {
			LoggerUtils.logError(logger, e, false);
		}
	}

    public static long getStartupDurationMillis() {
        return startupDurationMillis;
    }

    private static void reportStartedToWrapper() {
        String marker = System.getenv(WRAPPER_STARTED_FILE_ENV);
        if (marker == null || marker.isBlank()) {
            return;
        }
        try {
            Files.write(Path.of(marker), new byte[0]);
        } catch (IOException | RuntimeException e) {
            logger./**/warn("Cannot report the completed startup to the wrapper ({}): {}", marker, e.toString());
        }
    }

    public static void restart() {
        EmbeddedJetty.stop(true);
        Main.stopMQTT();
        LogbackConfigReloader.reloadLogbackConfiguration();
        MQTTMonitor.reset();
        Main.doRun();
    }
}