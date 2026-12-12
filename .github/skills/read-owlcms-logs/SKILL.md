---
name: read-owlcms-logs
description: "Use when: checking what the locally running owlcms server did, reading server WARN/ERROR traces, verifying a change after a restart, reading audit entries, or the user says 'check the log'. Keywords: owlcms.log, logs folder, server log, audit log, WARN, ERROR, startup.log, platform audit, competition_short, competition_full."
---

# Read OWLCMS Server Logs

The local development server writes its logs under the `owlcms` module, relative to its working directory:

```text
owlcms/logs/
```

Do not ask the user where the log is; read it there.

## Files

| File | Content |
|---|---|
| `owlcms/logs/owlcms.log` | Main server log (all levels). Rolls daily and every 10 MB to `owlcms/logs/owlcms_YYYY-MM-DD.N.log` (see `owlcms/src/main/resources/logback.xml`). |
| `owlcms/logs/startup.log` | Startup messages (when launched by the control panel or launcher). |
| `owlcms/logs/resources.log` | Resource loading. |
| `owlcms/logs/audit/` | Audit log, one pair of files per platform plus `competition`, per server run: `<PLATFORM>_short_<UTC timestamp>.log` (one line per entry: sequence, time, actor, action, athlete, attempt, values) and `<PLATFORM>_full_<UTC timestamp>.log` (same plus the JSON record and signature markers). |

The audit file names carry the UTC start time of the run; the newest timestamp is the current run.

## Reading

- Line format of `owlcms.log`: `HH:mm:ss.SSS LEVEL message [class:line method]`. Platform-specific lines start with the FOP prefix (see the `owlcms-logging-format` skill).
- The file is large; never read it whole. Search it:

```bash
grep -n ' WARN \| ERROR ' owlcms/logs/owlcms.log | tail -50
grep -n 'some message text' owlcms/logs/owlcms.log | tail -20
```

- Find the current run first: the server logs `owlcms <version> built <date>` at startup. Only consider lines after the last such line.

```bash
grep -n 'built 20' owlcms/logs/owlcms.log | tail -1
```

- Permanent warnings are written with `logger./**/warn(...)`; they are the lines meant for operators.
- For audit entries, search the newest short file:

```bash
ls -t owlcms/logs/audit/*_short_*.log | head
grep -h 'athlete.liftTime\|record\.' $(ls -t owlcms/logs/audit/competition_short_*.log | head -1)
```

## Do Not

- Do not edit, truncate, or delete log or audit files. Audit files are sealed and signed.
- Do not copy log contents that may contain secrets (passwords, tokens) into chat or files.
