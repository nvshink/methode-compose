# Business objectives

Methode Compose Editor serves Kotlin Multiplatform teams building native document and rich-text editing experiences across Android, iOS, Desktop/JVM and Web/Wasm. Its purpose is to reduce duplicated editing logic while allowing each application to supply its own interface and domain behavior.

The product aims to provide a shared document and editing contract, configurable schemas and extensions, replaceable UI, explicit format behavior, and optional integrations. A UI-independent core also supports headless tests and non-Compose consumers.

Success requires predictable editing, data preservation, accessible interaction and reliable platform input. Shared APIs alone do not establish platform readiness: release decisions depend on the documented test and device evidence.

Authentication, server deployment, billing, application permissions and attachment storage remain application responsibilities. Collaboration is a future optional integration, not a prerequisite for using the local editor.

The detailed [product vision](product-vision.md) records planned profiles and release ordering; it describes target material.
