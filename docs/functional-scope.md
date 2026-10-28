# Functional scope

This document separates observable source capabilities from target requirements. Source presence does not establish complete behavior or platform acceptance. The [dated status](implementation-status.md) and [evidence](evidence/README.md) provide the latest recorded checks, not a guarantee for subsequent changes.

## Capabilities present in the source

- A Kotlin core with document nodes, schema validation, selections, commands, transactions, history and input controllers.
- Compose editing surfaces with platform input adapters for Android, iOS, Desktop/JVM and Web/Wasm.
- A versioned canonical JSON codec and a lossy plain-text projection.
- A sample demonstrating editing, clipboard integration and format previews.
- Shared test fixtures and automated tests for core, formats and Compose state.

## Target contracts

The editor should preserve document data, use explicit transactions, support cross-block editing and provide predictable selection, clipboard and input behavior. Application UI can use Compose surfaces or integrate with the UI-independent controller. Format conversions must make loss and diagnostics explicit. Detailed requirements and boundaries are described in the [technical documentation](README.md#functional-and-technical-contracts).

Platform completeness, accessibility, IME behavior and performance are subject to the [quality plan](quality-plan.md) and [release gates](stage-9-release-gates.md). Collaboration and richer integrations are planned; their mention in a target document does not establish availability.
