package dev.methode.editor.core

/**
 * Stable identifier of a canonical document.
 * @property value Underlying identifier string.
 */
public data class DocumentId(public val value: String)

/**
 * Stable identifier of an addressable document node.
 * @property value Underlying identifier string.
 */
public data class NodeId(public val value: String)
