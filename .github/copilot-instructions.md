<!-- markdownlint-disable -->
# Copilot / Assistant Instructions for this repository

Purpose: provide concise, machine- and human-readable guidance for automated
assistants (CoPilot-style agents) working in this repository. This file is the
primary location assistants should read before taking actions.

## Quick human summary

- Run tests with Maven as described in the `run-maven-test` skill; test runs need no consent. Ask before any other build, packaging, installation, deployment, or application launch.
- Never add a Copilot `Co-authored-by` trailer to a commit message.
- Never exfiltrate secrets — use environment variables or the project's secrets manager.
- Always format shell commands for `bash`. On Windows, run them through WSL or Git Bash.
- Run shell commands directly; don't wrap them in `bash -lc`.
- Never use fully-qualified class names in new or edited Java source files. Prefer adding an import and using the short type name. Only use a fully-qualified name when a collision or other exceptional situation requires it.
- Never hard-code user-interface strings in UI elements. Use the translation system for all visible labels, messages, and button text. Hard-coded UI strings are allowed only for debugging purposes and only when explicitly authorized by the user.

Important: The file `shared/src/main/resources/i18n/translation4.csv` is managed by an external i18n tool and must never be edited by automated assistants or by hand in source control. Do not modify `translation4.csv` in this repository; use the external translation management system and the approved process instead.

To add or change translation keys, use `Translator.translate("KeyName")` in the code and follow the `update-translations` skill. It produces a TSV proposal file in `shared/src/main/resources/i18n/` that the maintainer imports into the external translation system before regenerating `translation4.csv`.

## Why these rules exist (big picture)

- This repository uses DCEVM (Dynamic Code Evolution Virtual Machine) and automatic code building during local development. Saving a modified Java source file can cause the running application to reload classes. Running full builds or performing device deployments without human consent may disrupt developers' workflows, so request permission before running such operations.

## Practical examples & patterns

- Temporary debug logs: use `logger.warn(...)` so debug lines are easy to find. Prefer adding the origin helper for clarity:

```java
logger.warn(LoggerUtils.whereFrom());
```

- Use `LoggerUtils.stackTrace()` only when a full dump is requested by the human reviewer.

## Thread safety: OwlcmsSession methods are risky

**IMPORTANT:** `OwlcmsSession.getLocale()` and `OwlcmsSession.withFop()` rely on `UI.getCurrent()` which returns `null` when called from background threads, callbacks, or spawned threads. This causes silent fallback to default values (the database default language or `Locale.ENGLISH`).

**Pattern to follow:** Capture values on the UI thread BEFORE entering callbacks/threads, then pass them explicitly:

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

**Translation language:** `Translator.getLocale()` (used by every `Translator.translate(...)` without a locale) resolves, in order: the locale bound for the current task, the current UI's locale (page code and every `ui.access` block), the database default, English. Pages get their UI locale in the `AppShell` before-enter listener. An explicit locale argument is always honored. For work handed to another thread or executor, wrap it with `Translator.propagate(task)` when started from a context that has the right language; where that context is lost (download handlers, servlets), capture the locale on the page and bind it with `Translator.withLocale(...)` / `Translator.callWithLocale(...)`. Unwrapped background work gets the database default, never another user's language.

## Key files and directories to inspect

- `pom.xml` — project build configuration (Maven).
- `owlcms/src/main/java/`, `shared/src/main/java/` — server-side Java sources (the `owlcms` and `shared` modules).
- `owlcms/src/main/frontend/` — web UI sources.

## Shell examples (always present as bash blocks)

Run a read-only Maven query (safe) — note: still ask before running builds:

```bash
mvn -q -DskipTests help:effective-pom
```

When running python scripts, use `python3` directly, without venvs or activate scripts (see the `run-python-script` skill):

```bash
python3 script.py
```

Common local developer commands (preferred forms):

```bash
# Compile only (fast check; do not run package locally)
mvn -DskipTests compile

# Run the full test suite (slower)
mvn test

# Run a single test class (see the run-maven-test skill for suites and reports)
mvn -pl owlcms -am -Dtest=MyTestClass -DfailIfNoTests=false -Dsurefire.failIfNoSpecifiedTests=false test

# If you must produce a distributable artifact in CI only, use package in CI
# Do NOT run `mvn package` in local/editor automation; prefer `mvn -DskipTests compile`.
```

## Agent checklist before any action
0. Never run `git commit`, `git push`, or otherwise write changes to remote repositories without explicit human authorization. If you need to commit or push, ask for approval and wait for the user to perform the action or explicitly grant permission.

1. If an action builds (other than a Maven test run), packages, deploys, or touches devices, request explicit human consent.
2. Never print or store secrets in logs or PRs.
3. Prefer non-destructive, read-only analyses (grep, static analysis) unless approved.

## Special-case: JBR / bundled JDK in workspace

- Detection: check `java.configuration.runtimes` in the workspace (see `jfl.code-workspace`). If the configured `path` contains `jbr` (for example `jbr_jcef...`) the developer is using a JetBrains Runtime/IDE-bundled JDK.
- Behavior: do NOT prompt the user to run a full `mvn` compile when the workspace uses a JBR runtime. Instead, ask the user to reload the IDE window or refresh the project classpath so the language server picks up the bundled JDK.

Example prompt to show the user:

I detected a bundled JBR runtime in your workspace settings (e.g. `jbr_jcef...`). There's no need to run `mvn` now — please reload the VS Code window (Command Palette -> "Developer: Reload Window") or re-open the workspace to refresh the Java language server.

This avoids unnecessary builds while the IDE-provided JDK is in use.

## Windows Git Bash shell specifics

- **File/application opening**: Use `explorer <path>` to open files or folders in the user's default application. Do NOT use `start <path>` as it does not work reliably in Git Bash on Windows. Example:
  ```bash
  explorer "I:\My Drive\records\WFA\WFA_owlcms_2025-11-06.xlsx"
  ```
