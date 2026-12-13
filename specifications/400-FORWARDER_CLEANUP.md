# Remove the Legacy HTTP Forwarder and the Unused Payload Builders

Future item, to be detailed. OWLCMS only.

## Context

Two forwarders exist. `WebSocketEventForwarder` is the supported one and feeds the
tracker. `EventForwarder` is the earlier HTTP forwarder; it was not meant to be supported
past version 68, but it is still in the code and still starts when a forwarding
destination has an HTTP URL.

`ForwarderPayloadBuilder` (package `monitors.websocket`) holds a third copy of the code
that builds the timer, decision and jury messages. That copy has never been called: the
class arrived in one commit (2025-12) and `WebSocketEventForwarder` kept its own private
methods.

Every change to a forwarded message therefore has three places to edit, two of which are
obsolete or unused. This came up while adding the per-athlete extra minute (OWLCMS 69.1):
the feature deliberately leaves `EventForwarder` and the unused builder method as they
were.

## Starting inventory

Found by searching the code in 2026-11; to be completed when the item is taken up.

- `monitors/EventForwarder.java` (about 2200 lines), created per platform by
  `ForwarderSetup.initializeForFop` and `reinitializeForAllFOPs` for destinations with an
  HTTP URL.
- Its references: the `eventForwarder` field, getter, setter and unregistration in
  `FieldOfPlay`; `MQTTMonitor` clears it; `ForwardingDestination.isHttp`.
- `ForwarderPayloadBuilder`: 8 of its 11 public methods have no caller.
  - `createTimer`, `createDecision`, `createJuryEvent`, `buildTranslationMap`,
    `populateRecordInfo`, `getObjectMapper` and `convertParameterValue` are unused.
  - `convertJsonValue` is only reached from two of those.
  - `exportCompetitionData`, `exportCompetitionDataStatic` and `computeParametersHash`
    are used and stay.
- Specifications and documentation that still describe the HTTP forwarder as an option,
  for example `380-TRACKER_TRANSLATION_KEYS.md`.

## To decide

- Whether an HTTP destination in an existing configuration is refused with a message,
  ignored, or migrated.
- Whether the unused builder methods are deleted, or `WebSocketEventForwarder` is
  switched to them so that a single copy remains.
