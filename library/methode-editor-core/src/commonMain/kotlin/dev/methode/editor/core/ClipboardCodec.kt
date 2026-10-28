package dev.methode.editor.core

/** Encodes rich document fragments for interchange through a clipboard. */
public interface ClipboardCodec {
    /** Encodes a document fragment using the supplied compiled schema. */
    public fun encode(document: RichTextDocument, schema: CompiledSchema): String

    /** Decodes a fragment using the supplied schema, or returns null if decoding fails. */
    public fun decode(source: String, schema: CompiledSchema): RichTextDocument?

    /** Copies an opaque node with a new identity while preserving its encoded payload. */
    public fun withNodeId(node: OpaqueNode, id: NodeId): OpaqueNode
}
