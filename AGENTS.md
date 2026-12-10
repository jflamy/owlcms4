# Development Guidance

## General Rules

- Never exfiltrate secrets. Use environment variables or the project's secrets manager, and never print or store secrets in logs or PRs.
- Prefer non-destructive, read-only analyses (grep, static analysis) unless approved.
- Never use fully-qualified class names in new or edited Java source files. Prefer adding an import and using the short type name. Only use a fully-qualified name when a collision or other exceptional situation requires it.
- Never hard-code user-interface strings in UI elements. Use the translation system for all visible labels, messages, and button text. Hard-coded UI strings are allowed only for debugging purposes and only when explicitly authorized by the user.

## Git Commits

- Never run `git commit`, `git push`, or otherwise write changes to remote repositories without explicit human authorization. If you need to commit or push, ask for approval and wait for the user to perform the action or explicitly grant permission.
- Never add a Copilot `Co-authored-by` trailer to a commit message.

## Shell

Development is on macOS, and the shell is zsh, not bash. Commands that work in bash can fail in zsh:

- A glob that matches nothing is an error (`no matches found`) instead of being passed through. Quote patterns meant for the command, such as `git ls-files '*.java'` or `find . -name '*.java'`.
- Unquoted variables are not split into words. Use an array when a variable holds several arguments.
- Put text containing `!` in single quotes.

For anything longer than a one-liner, write a script with a bash shebang and run it with `bash script.sh`. Run shell commands directly; don't wrap them in `bash -lc`.

Run Python scripts with `python3` directly, without venvs or activate scripts (see the `run-python-script` skill):

```bash
python3 script.py
```

## Builds and Tests

- Run tests with Maven as described in the `run-maven-test` skill; test runs need no consent. Ask before any other build, packaging, installation, deployment, application launch, or action that touches devices.
- Why: this repository uses DCEVM (Dynamic Code Evolution Virtual Machine) and automatic code building during local development. Saving a modified Java source file can cause the running application to reload classes. Running full builds or performing device deployments without human consent may disrupt developers' workflows.

Common commands:

```bash
# Read-only Maven query
mvn -q -DskipTests help:effective-pom

# Compile only (fast check; do not run package locally)
mvn -DskipTests compile

# Run the full test suite (slower)
mvn test

# Run a single test class (see the run-maven-test skill for suites and reports)
mvn -pl owlcms -am -Dtest=MyTestClass -DfailIfNoTests=false -Dsurefire.failIfNoSpecifiedTests=false test

# If you must produce a distributable artifact in CI only, use package in CI
# Do NOT run `mvn package` in local/editor automation; prefer `mvn -DskipTests compile`.
```

### JBR / bundled JDK in workspace

- Detection: check `java.configuration.runtimes` in the workspace (see `jfl.code-workspace`). If the configured `path` contains `jbr` (for example `jbr_jcef...`) the developer is using a JetBrains Runtime/IDE-bundled JDK.
- Behavior: do NOT prompt the user to run a full `mvn` compile when the workspace uses a JBR runtime. Instead, ask the user to reload the IDE window or refresh the project classpath so the language server picks up the bundled JDK.

Example prompt to show the user:

I detected a bundled JBR runtime in your workspace settings (e.g. `jbr_jcef...`). There's no need to run `mvn` now — please reload the VS Code window (Command Palette -> "Developer: Reload Window") or re-open the workspace to refresh the Java language server.

This avoids unnecessary builds while the IDE-provided JDK is in use.

## Key Files and Directories

- `pom.xml` — project build configuration (Maven).
- `owlcms/src/main/java/`, `shared/src/main/java/` — server-side Java sources (the `owlcms` and `shared` modules).
- `owlcms/src/main/frontend/` — web UI sources.

## Architecture Principles

- Avoid the session globals (`OwlcmsSession`, `UI.getCurrent()`) as much as possible. Capture the values at the edge, on the UI thread where the action starts, and pass them down as parameters.
- Avoid disguised globals (`ThreadLocal`, including `AuditContext`) as much as possible. Capture the values and pass them down as parameters, including to background work.
- Log and audit where the act takes place, in the back end, with the cause passed in by the caller. For audit entries, the caller captures an `AuditOrigin` (who, and where the action was triggered from) and passes it down to the function that makes the change.

## Vaadin Concurrency

- Never perform blocking work on the Vaadin UI thread or inside `ui.access(...)`. Run network requests, command execution, and other I/O in a background worker.
- Capture the `UI` on the UI thread and pass it explicitly to background work. Do not call `UI.getCurrent()` from a worker thread.
- Use `ui.access(...)` only to apply the completed result to components, and keep that block as short as possible.
- Treat `ui.access(...)` as a sequencing mechanism, not a reentrant lock. Calling `ui.access(...)` from code already executing in `ui.access(...)` queues the inner block for later execution; it does not mean that the inner block already owns the UI lock. Avoid nested calls.

### OwlcmsSession methods are risky off the UI thread

`OwlcmsSession.getLocale()` and `OwlcmsSession.withFop()` rely on `UI.getCurrent()` which returns `null` when called from background threads, callbacks, or spawned threads. This causes silent fallback to default values (the database default language or `Locale.ENGLISH`).

Capture values on the UI thread BEFORE entering callbacks/threads, then pass them explicitly:

```java
// WRONG - will get wrong locale in upload callback
UploadHandler.inMemory((metadata, data) -> {
    Locale locale = OwlcmsSession.getLocale();  // Returns ENGLISH, not user's locale!
});

// CORRECT - capture before callback
Locale capturedLocale = OwlcmsSession.getLocale();  // Captured on UI thread
UploadHandler.inMemory((metadata, data) -> {
    // Use capturedLocale here
});
```

When creating processors or handlers that run in background threads, pass the locale (or FOP) as a constructor parameter rather than retrieving it inside the thread.

## Translations

The file `shared/src/main/resources/i18n/translation4.csv` is managed by an external i18n tool and must never be edited by automated assistants or by hand in source control. Use the external translation management system and the approved process instead.

To add or change translation keys, use `Translator.translate("KeyName")` in the code and follow the `update-translations` skill. It produces a TSV proposal file in `shared/src/main/resources/i18n/` that the maintainer imports into the external translation system before regenerating `translation4.csv`.

**Translation language:** `Translator.getLocale()` (used by every `Translator.translate(...)` without a locale) resolves, in order: the locale bound for the current task, the current UI's locale (page code and every `ui.access` block), the database default, English. Pages get their UI locale in the `AppShell` before-enter listener. An explicit locale argument is always honored. For work handed to another thread or executor, wrap it with `Translator.propagate(task)` when started from a context that has the right language; where that context is lost (download handlers, servlets), capture the locale on the page and bind it with `Translator.withLocale(...)` / `Translator.callWithLocale(...)`. Unwrapped background work gets the database default, never another user's language.

## Logging

- Temporary debug logs: use `logger.warn(...)` so debug lines are easy to find. Prefer adding the origin helper for clarity:

```java
logger.warn(LoggerUtils.whereFrom());
```

- Use `LoggerUtils.stackTrace()` only when a full dump is requested by the human reviewer.
- For permanent warnings and FOP-prefixed logs, follow the `owlcms-logging-format` skill.
