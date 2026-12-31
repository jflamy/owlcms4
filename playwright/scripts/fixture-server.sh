#!/usr/bin/env bash
# fixture-server.sh - start a dedicated in-memory owlcms for a Playwright run and stop it when the run ends.
# Sourced by the run scripts, not run directly. The caller sets MODULE_DIR, REPO_DIR, FIXTURE, SERVER_PORT,
# SERVER_MQTT_PORT and SERVER_MQTT_WS_PORT, and may set SERVER_LOG.
# The classes are those of owlcms/target/classes and shared/target/classes; the rest of the classpath comes from
# playwright/owlcms-cp.txt (scripts/build-owlcms-classpath.sh, run once and after a dependency change).

OWLCMS_CP_FILE="$MODULE_DIR/owlcms-cp.txt"
SERVER_LOG="${SERVER_LOG:-$MODULE_DIR/logs/fixture-server.log}"
# its own working directory: logs, audit trail and MQTT data stay apart from those of the development server and of
# another run on other ports
SERVER_DIR="$MODULE_DIR/target/fixture-server-$SERVER_PORT"
SERVER_PID=""

if [[ ! -f "$OWLCMS_CP_FILE" ]]; then
    echo "owlcms-cp.txt not found in $MODULE_DIR; run $MODULE_DIR/scripts/build-owlcms-classpath.sh once" >&2
    exit 1
fi
if [[ ! -f "$FIXTURE" ]]; then
    echo "fixture not found: $FIXTURE" >&2
    exit 1
fi
for port in "$SERVER_PORT" "$SERVER_MQTT_PORT" "$SERVER_MQTT_WS_PORT"; do
    if lsof -nP -iTCP:"$port" -sTCP:LISTEN > /dev/null 2>&1; then
        echo "port $port is already in use; choose others with --server-port, --server-mqtt-port, --server-mqtt-ws-port" >&2
        exit 1
    fi
done

stop_server() {
    if [[ -n "$SERVER_PID" ]] && kill -0 "$SERVER_PID" 2> /dev/null; then
        echo "stopping the owlcms server (pid $SERVER_PID)"
        # MainWrapper stops owlcms when it is told to stop, as it does on Control-C; owlcms is told as well so
        # that it shuts down at once
        for child in $(pgrep -P "$SERVER_PID" || true); do
            kill -TERM "$child" 2> /dev/null || true
        done
        kill -TERM "$SERVER_PID" 2> /dev/null || true
        wait "$SERVER_PID" 2> /dev/null || true
    fi
    SERVER_PID=""
}
trap stop_server EXIT
trap 'exit 130' INT TERM

mkdir -p "$SERVER_DIR/bin" "$(dirname "$SERVER_LOG")"
# owlcms opens its home page with the "open" command (xdg-open on Linux) when it is ready: the server of the run gets
# commands that do nothing, so that no tab appears in the browser of the user
for command in open xdg-open; do
    printf '#!/bin/sh\nexit 0\n' > "$SERVER_DIR/bin/$command"
    chmod +x "$SERVER_DIR/bin/$command"
done
echo "starting owlcms on port $SERVER_PORT (MQTT $SERVER_MQTT_PORT) from $FIXTURE; log: $SERVER_LOG"
(
    cd "$SERVER_DIR"
    export PATH="$SERVER_DIR/bin:$PATH"
    export OWLCMS_MEMORYMODE=true
    export OWLCMS_LOADJSON="$FIXTURE"
    export OWLCMS_PORT="$SERVER_PORT"
    export OWLCMS_ENABLEEMBEDDEDMQTT=true
    export OWLCMS_MQTTPORT="$SERVER_MQTT_PORT"
    export OWLCMS_MQTTWSPORT="$SERVER_MQTT_WS_PORT"
    export OWLCMS_ENABLEEVENTFORWARDING=false
    exec java -ea -Dvaadin.devmode.devTools.enabled=false -Dlogback.configurationFile=logback-console.xml \
        --add-opens=jdk.unsupported/sun.misc=ALL-UNNAMED --add-opens=java.base/jdk.internal.misc=ALL-UNNAMED \
        --enable-native-access=ALL-UNNAMED \
        -cp "$REPO_DIR/owlcms/target/classes:$(cat "$OWLCMS_CP_FILE")" app.owlcms.MainWrapper
) > "$SERVER_LOG" 2>&1 &
SERVER_PID=$!

# the server answers before the fixture is loaded: wait for the end of its startup. The first start after a
# frontend change rebuilds the Vaadin development bundle, which takes a few minutes.
for ((i = 0; i < 600; i++)); do
    if grep -q "OWLCMS Ready" "$SERVER_LOG" 2> /dev/null; then
        break
    fi
    if ! kill -0 "$SERVER_PID" 2> /dev/null; then
        echo "the owlcms server stopped during startup; see $SERVER_LOG" >&2
        tail -n 20 "$SERVER_LOG" >&2
        exit 1
    fi
    sleep 1
done
if ! grep -q "OWLCMS Ready" "$SERVER_LOG" 2> /dev/null; then
    echo "the owlcms server did not finish starting within 10 minutes; see $SERVER_LOG" >&2
    exit 1
fi
echo "owlcms is ready"
