#!/usr/bin/env bash
# run-vaadin-check.sh - realistic check of owlcms through the browser, to run after each update of Vaadin.
# The weigh-in form is downloaded, one athlete is weighed in, the empty protocol is downloaded, the athlete takes the six
# lifts, the session results are exported and the medal ceremony is run. The clock, the referees and the four jurors are
# simulated with MQTT.
# Before the lifting, the Announcer goes through the countdown and the introductions of the athletes and the officials.
# The first snatch shows the clock stage by stage; the Marshal changes the weight of the second snatch.
# The break before clean and jerk is ended from the break dialog of the Announcer.
# The Adjudication Panel (jury of four, Video Playback Technology) reverses the first clean and jerk, which is reported
# stage by stage; the jury agrees with the referees on the other lifts, of which two are missed.
# At the end the Announcer starts the medal ceremony, then moves on to the next session and starts a short countdown to
# the snatch, which runs out: the public scoreboard shows the medals until the ceremony is ended.
#
# Report, with the screenshots of every stage: playwright/reports/vaadin-check/index.html
#
# After a change of the Vaadin version, rebuild the server classpath first: scripts/build-owlcms-classpath.sh
# Build the runner once: mvn -pl playwright compile dependency:build-classpath -Dmdep.outputFile=cp.txt
#
# The script starts its own in-memory owlcms (see fixture-server.sh) and stops it at the end.
# Options: --headed (show the browser) --server-port=7170 --server-mqtt-port=7171 --server-mqtt-ws-port=7172
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
MODULE_DIR="$(dirname "$SCRIPT_DIR")"
REPO_DIR="$(dirname "$MODULE_DIR")"
export PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1

CP_FILE="$MODULE_DIR/cp.txt"
if [[ ! -f "$CP_FILE" ]]; then
    echo "cp.txt not found in $MODULE_DIR; build the playwright module first (mvn -pl playwright compile dependency:build-classpath -Dmdep.outputFile=cp.txt)" >&2
    exit 1
fi

SERVER_PORT=7170
SERVER_MQTT_PORT=7171
SERVER_MQTT_WS_PORT=7172
ARGS=()
for arg in "$@"; do
    case "$arg" in
        --server-port=*) SERVER_PORT="${arg#*=}" ;;
        --server-mqtt-port=*) SERVER_MQTT_PORT="${arg#*=}" ;;
        --server-mqtt-ws-port=*) SERVER_MQTT_WS_PORT="${arg#*=}" ;;
        *) ARGS+=("$arg") ;;
    esac
done

FIXTURE="$MODULE_DIR/target/vaadin-fixture.json"
SERVER_LOG="$MODULE_DIR/logs/vaadin-check-server.log"
ATHLETE="$(python3 "$SCRIPT_DIR/make-vaadin-fixture.py" "$FIXTURE")"

# shellcheck source=fixture-server.sh
source "$SCRIPT_DIR/fixture-server.sh"

VAADIN="$(tr ':' '\n' < "$OWLCMS_CP_FILE" | sed -n 's/.*\/flow-server-\([0-9][^\/]*\)\.jar$/\1/p' | head -n 1)"
STATUS=0
java -cp "$MODULE_DIR/target/classes:$(cat "$CP_FILE")" playwright.VaadinCheck \
    --out="$MODULE_DIR/reports/vaadin-check" --base="http://localhost:$SERVER_PORT" \
    --mqtt="tcp://localhost:$SERVER_MQTT_PORT" --session=V1 --athlete="$ATHLETE" --vaadin="$VAADIN" \
    --timing="$REPO_DIR/owlcms/src/main/resources/timing/timing.properties" --server-log="$SERVER_LOG" \
    ${ARGS[@]+"${ARGS[@]}"} || STATUS=$?
exit "$STATUS"
