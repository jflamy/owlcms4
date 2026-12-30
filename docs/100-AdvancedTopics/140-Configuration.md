Parameters can be set in several ways:

1. As Java System Properties
   1. On Mac OS, Linux and RaspberryOS, on the java command line using the `-Dvariable=value` syntax, immediately after the java word.
      `java -Dport=80 owlcms.jar`
   2. On Windows, in the `owlcms.l4j.ini` file which is read by the `owlcms.exe` file
2. As Environment Variables.  See the table below to see the correspondence with System Properties
   1. On Windows, these are set using the control panel.  Click on the windows icon at the bottom left and type `envi` .  Select `Edit the Environment Variables for your account` and add the variable name and value you need.
      Setting the variable `OWLCMS_PORT` to the value `80` is the same as using `-Dport=80`.
   2. On Mac OS, Linux and RaspberryOS, these are set in the `~/.bash_profile` file.  Google a tutorial if not familiar with this process.
   3. On Fly.io, use the `flyctl secrets set NAM1E=VALUE1 NAME2=VALUE2`... command.
   4. In Docker, use the ENV command.

| System Property Name (-D) | Environment Variable Name | Description                                                  |
| ------------------------- | ------------------------- | ------------------------------------------------------------ |
| port                      | OWLCMS_PORT               | default = 8080<br />HTTP Port used by the various displays   |
| memoryMode                | OWLCMS_MEMORYMODE         | default=false<br />if true, run an in-memory copy of the data.  Data is lost when the server is stopped. Useful for testing, the data in the regular database is not touched. |
| resetMode                 | OWLCMS_RESETMODE          | default=false<br />If true, erase the database completely and recreate the database tables using the current OWLCMS_INITIALDATA (by default, EMPTY_COMPETITION) |
| initialData               | OWLCMS_INITIALDATA        | default=EMPTY_COMPETITION<br />Used together with OWLCMS_RESETMODE=true<br />Possible Values: <br />EMPTY_COMPETITION : empty database, ready for competition.<br />LARGEGROUP_DEMO : Insert a full 20-athlete group and typical-sized groups<br />SINGLE_ATHLETE_GROUPS : Insert groups with a single athlete, useful to rehearse breaks and end-of-group situations.<br />BENCHMARK: insert 80+ sessions of 14 athletes running on 4 concurrent platforms for running large stress tests. |
| masters                   | OWLCMS_MASTERS            | default=false<br />Change the weigh-in order to follow Masters conventions (older groups first) |
| locale                    | OWLCMS_LOCALE             | if locale is not set, the language of a given display will be that of the requesting browser.  If locale is set to an [ISO 639-1 language code](https://en.wikipedia.org/wiki/List_of_ISO_639-1_codes) then that language will be used for all displays.<br />Optionally, there can be an [ISO 3166-2 country code](https://en.wikipedia.org/wiki/List_of_ISO_3166_country_codes) appended after an underscore.<br />Therefore, `fr` designates French, and `fr_CA` designates the Canadian variant for French.<br /><u>Has priority over the locale set in the database.</u> |
| pin                       | OWLCMS_PIN                | If defined, the provided password will be required to use the pages for the officials. The displays are not affected, see `displayPin`. Simple Access mode only: ignored with user accounts.<br /><u>Has priority over the password set in the application database.</u> An empty value is ignored.<br />If you forget the password, or if the list of authorized addresses locks you out, use the control panel token as the password (copy icon on the OWLCMS tab of the control panel). Then correct the settings on the Administration page. |
| ip                        | OWLCMS_IP                 | If defined, the pages for the officials can only be used from the address specified (or one of the comma-separated addresses, without spaces). Each address must be a complete numerical address like `24.157.203.237`. Domain names and ranges are not supported.<br />The displays are not affected, see `displayList`. If there is a password, it is still required. Simple Access mode only: ignored with user accounts.<br /><u>Has priority over the access list set in the application database.</u> An empty value turns off the list in the database. |
| displayPin                | OWLCMS_DISPLAYPIN         | If defined, the provided password will be required to open the displays. Simple Access mode only: ignored with user accounts.<br /><u>Has priority over the display password set in the application database.</u> An empty value is ignored. |
| displayList               | OWLCMS_DISPLAYLIST        | If defined, the displays can only be opened from the address specified (or one of the comma-separated addresses). Same format as `ip`. Simple Access mode only: ignored with user accounts.<br /><u>Has priority over the display address list set in the application database.</u> An empty value turns off the list in the database. |
| mqttServer                | OWLCMS_MQTTSERVER         | If defined, owlcms will connect to the MQTT host and listen for referee decisions sent over MQTT, and will enable sending  reminders  or summoning referees.<br />If NOT defined, owlcms starts an MQTT server itself, and connects to the embedded server.<br />Note that if you set this to 127.0.0.1, owlcms will try to connect to a locally running MQTT Server, and will NOT start its own. |
| mqttPort                  | OWLCMS_MQTTPORT           | default=1883<br />When running the embedded MQTT server, this is the port that clients will use, and only non-TLS connections are accepted.<br />When connecting to an external server, if the port starts with 8 then a TLS connection will be used (mqtts without mutual authentication - no client certificate is used). |
| mqttWsPort                | OWLCMS_MQTTWSPORT         | default=9090<br />Advanced/internal setting for the embedded Moquette MQTT-over-WebSocket listener used by the owlcms `/mqtt` proxy. Normally leave this unchanged; clients should connect through the normal owlcms HTTP port using the `/mqtt` path and the `mqtt` WebSocket subprotocol. |
| mqttUserName              | OWLCMS_MQTTUSERNAME       | User name for the MQTT server.<br />When running the embedded server, this is the user name that the devices must provide. <u>Has priority over the user name set in the application database.</u><br />If not defined, the user name in the database is used. If there is none, any device can connect.<br />**If defined with an empty value, security is turned off**: any device can connect, even if there is a user name in the database. |
| mqttPassword              | OWLCMS_MQTTPASSWORD       | Password for the MQTT server.<br />When running the embedded server, this is the password that the devices must provide. <u>Has priority over the password set in the application database.</u> It is only checked when there is a user name, so set both.<br />If defined with an empty value, the password in the database is not used, and the devices must provide an empty password.<br />When using an external server, this is the password to use<br />The file from which this value is fetched should be protected from indiscrete eyes. |
| enableEmbeddedMqtt        | OWLCMS_ENABLEEMBEDDEDMQTT | default=true<br />If explicitly set to false, the embedded MQTT server will not be started. |
| (environment only)        | OWLCMS_MDNS               | Announce a LAN hostname before web-server and database startup. Unset defaults to `owlcms` (`owlcms.local`); another value selects a different name. An empty value, `false`, or `off` disables announcement. Announcement is automatically skipped on fly.io (detected from `FLY_APP_NAME`) and for remote database configurations detected from `JDBC_DATABASE_URL`, `DATABASE_URL`, and `POSTGRES_HOST`. This replaces the persisted `disableMdns` feature switch; no database initialization is needed. |
| (environment only)        | OWLCMS_LOCALDIR           | Folder to use instead of `local` for the files that replace the ones provided with OWLCMS. See [Local Override Files](#local-override-files). |
| cssEdit                   | OWLCMS_CSSEDIT            | default=false<br />If false, a fake timestamp is added to the file names, to force the browser to fetch them again. The fake timestamp changes when the server is restarted.  Restarting the server ensures that the files are fetched again.<br />If true, the css and image files are fetched using the same name they have on the disk.  This makes it easier to use the development mode features of the browser to work. |
| useCompetitionDate        | OWLCMS_USECOMPETITIONDATE | default=false<br />If present and true, the ages will be computed relative to the stored competition date.  Useful when loading a database from a previous year. |
| featureSwitches           | OWLCMS_FEATURESWITCHES    | List of feature switches.  Overrides the ones in the database. |

### Local Override Files

Templates, styles, age groups, flags, translations, etc. can be replaced by your own files. See [Packaging Local Settings](./070-UploadingLocalSettings.md). When OWLCMS starts, it uses the first of these that it finds:

1. the zip file stored in the database;
2. the folder given by the `OWLCMS_LOCALDIR` environment variable, if that folder exists;
3. the `local` folder of the OWLCMS installation.

Only one of them is used. They are not combined. For the files that are not found there, the ones provided with OWLCMS are used.

If the folder given by `OWLCMS_LOCALDIR` does not exist, an error is written in the log and the `local` folder is used.

### Athlete Timer Parameters

The athlete timer milestones can be changed by copying `timing/timing.properties` to the `local/` directory, or to the directory set by `OWLCMS_LOCALDIR`, and editing the millisecond values. The following environment variables override the corresponding file values.

| Environment Variable Name          | Description                                      |
| ---------------------------------- | ------------------------------------------------ |
| OWLCMS_ATHLETE_TIMER_ONE_MINUTE    | Overrides the `athleteTimerOneMinute` value.     |
| OWLCMS_ATHLETE_TIMER_TWO_MINUTES   | Overrides the `athleteTimerTwoMinutes` value.    |

### Decision and Jury Display Durations

The same `timing/timing.properties` file sets how long the referee decision and the jury outcome stay on the displays, in milliseconds. A missing key keeps its default.

| Key                       | Default | Description                                                                 |
| ------------------------- | ------- | --------------------------------------------------------------------------- |
| minimumDownSignalDuration | 1000    | In immediate-decision mode, minimum time in milliseconds before the down signal is replaced by the referee decision. The down signal stays longer if the last referee has not decided. Values are limited to 0–2500. |
| decisionVisibleDuration   | 3500    | How long the referee decision is shown before the competition moves to the next athlete. Also how long the attempt board shows a jury outcome before going back to the current athlete. Values below 3500 are raised to 3500. |
| juryDecisionHold          | 5000    | How long the attempt board stays on the athlete under review after the last jury vote. |
| juryOutcomeCardDuration   | 5000    | How long the attempt board shows the jury outcome card.                     |
| decisionBlockHold         | 20000   | How long the scoreboard decision block shows the prior decision or the jury outcome. |

### Remote Public Results and Video parameters

| System Property Name (-D) | Environment Variable Name | Description                                                  |
| ------------------------- | ------------------------- | ------------------------------------------------------------ |
| enableEventForwarding     | OWLCMS_ENABLEEVENTFORWARDING | default=true<br />If explicitly set to false, disables all event forwarding, including connections configured in the application UI and destinations supplied through environment variables. Setting OWLCMS_REMOTE or OWLCMS_VIDEODATA to an empty value only omits that environment destination; it does not disable connections configured in the UI. |
| tracker                   | OWLCMS_TRACKER            | Address of the built-in tracker (example: `ws://localhost:8096/ws`), in addition to all the other connections. Set by the Control Panel when it starts the built-in tracker with owlcms. For any other tracker, use OWLCMS_VIDEODATA or the connections configured in the application. |
| trackerKey                | OWLCMS_TRACKERKEY         | Secret shared between owlcms and the built-in tracker. The Control Panel creates a new one at each launch. |
| remote                    | OWLCMS_REMOTE             | Adds a public-results destination to the connections configured in the application database.<br />Example: https://results.fly.io (remote cloud) or http://192.168.1.101:8082 (local network without HTTPS). |
| updateKey                 | OWLCMS_UPDATEKEY          | Secret shared between owlcms and publicresults. An arbitrary sequence of characters. |
| videodata                 | OWLCMS_VIDEODATA          | Adds a video-data destination to the connections configured in the application database. The Control Panel uses this variable to communicate its event-forwarding destination to owlcms. The same competition events are sent to this URL for software that updates video screens, such as https://github.com/nemikor-solutions/wise-eyes.<br />Beware of the spelling. |
| videoDataKey              | OWLCMS_VIDEODATAKEY       | Same as OWLCMS_UPDATEKEY but to communicate with OWLMCS_VIDEODATA |

### JDBC Parameters

The following parameters are used to control where the database is found.  For Postgresql, it is usually more convenient to use Postgres-specific values, see below.  When using H2, these values are normally computed by the program, and don't need to be changed, except perhaps when using Docker and storing the database on a volume.

These values are provided as environment variables or as Java definitions.  When passing them as Java definitions, use the syntax `-DJDBC_DATABASE_USERNAME=owlcms`  (each parameter has a separate `-D`)  When using environment variables, there is no `-D`. 

| Environment Variable Name | Description                                                  |
| ------------------------- | ------------------------------------------------------------ |
| JDBC_DATABASE_URL         | H2 default:  `jdbc:h2:file:./database/owlcms-h2-v2`<br />Postgres format: `jdbc:postgresql://localhost:5432/owlcms_db`<br />H2 is only supported as an embedded database: `jdbc:h2:file:path` or a named `jdbc:h2:mem:name`. H2 server URLs (`tcp:`, `ssl:`), `AUTO_SERVER`, `FILE_LOCK`, `INIT` and any option other than `DB_CLOSE_DELAY`, `TRACE_LEVEL_FILE` and `TRACE_LEVEL_SYSTEM_OUT` are rejected at startup. owlcms no longer exposes an H2 server port; to inspect the database with an H2 tool, stop owlcms first. |
| JDBC_DATABASE_USERNAME    | username for the database                                    |
| JDBC_DATABASE_PASSWORD    | password for the database.                                   |


### Postgresql Parameters

These parameters can be used instead of the JDBC parameters if the database is Postgres.  For example, these are the parameters used with Docker. 

These values are provided as environment variables or as Java definitions.  When passing them as Java definitions, use the syntax `-DPOSTGRES_PORT=5432` (each parameter has a separate `-D`)  When using environment variables, there is no `-D`. 

| Environment Variable Name | Description                                              |
| ------------------------- | -------------------------------------------------------- |
| POSTGRES_HOST             | address of postgres server                               |
| POSTGRES_PORT             | port number of the postgres server (5432 is the default) |
| POSTGRES_DB               | name of postgres database                                |
| POSTGRES_USER             | name of postgres user                                    |
| POSTGRES_PASSWORD         | password for postgres password                           |