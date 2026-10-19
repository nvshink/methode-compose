package dev.methode.editor.core

/** Encodes rich document fragments for interchange through a clipboard. */
public interface ClipboardCodec {
    public fun encode(document: RichTextDocument, schema: CompiledSchema): String

    public fun decode(source: String, schema: CompiledSchema): RichTextDocument?

    /** Copies an opaque node with a new identity while preserving its encoded payload. */
    public fun withNodeId(node: OpaqueNode, id: NodeId): OpaqueNode
}
