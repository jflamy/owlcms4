# Tracker 3: Remove V1 Support

Future item, to be detailed. It applies to tracker 3 only (repositories `tracker` and
`tracker-core`); nothing changes in OWLCMS or in the current tracker.

## Context

The tracker no longer needs anything from the V1 format: OWLCMS sends V2 only, and
`tracker-core` already requires protocol version 69.0.0 (`MINIMUM_PROTOCOL_VERSION`) and
routes every database to the V2 parser. V1 code and "legacy" fallbacks are still present.

This came up while adding the per-athlete extra minute (OWLCMS 69.1). A reader that
ignores the warning thresholds OWLCMS sends and infers them from the clock duration
treats an extra short clock (2:00, no initial warning) as a normal long clock (2:00,
initial warning at 1:30), and gives an extra long clock (3:00) no warnings at all.

## Starting inventory

Found by searching both repositories in 2026-11; to be completed when the item is taken
up.

- `tracker/src/lib/server/parser-v1.js` and `format-detector.js`: the V1 database parser
  and the V1/V2 detection. No other file imports them.
- `tracker/src/lib/server/parser-v2.js` and `protocol-config.js`: copies of the
  `tracker-core` files of the same name. No other file imports them.
- Warning thresholds inferred from the duration (120000 gives 90000 and 30000, 60000
  gives 30000), in three places: `tracker-core/src/competition-hub.js`,
  `tracker-core/src/utils/timer-decision-helpers.js` and `tracker/src/lib/timer-logic.js`.
- `tracker-core/src/competition-hub.js`: the comment on `parseFullCompetitionData` still
  describes V1 detection; the "legacy" combined state, the `d1`/`d2`/`d3` decision
  payload and lift values sent as plain numbers are still accepted.
- `tracker-core/src/websocket/binary-handler.js`: the frame header without a version, and
  the `flags` and `pictures` message types.
- `tracker/src/plugins/books`: branches for a "V1 export" that compute values from the
  actual lifts.

## To decide

- Which fallbacks are V1 leftovers, and which are still needed for a V2 sender older
  than the minimum version or for other V2 readers and recordings.
- Whether the thresholds must always be explicit, so that a missing value is reported
  instead of being inferred from the duration.
