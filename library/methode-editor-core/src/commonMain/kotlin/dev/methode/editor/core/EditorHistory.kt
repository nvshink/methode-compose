package dev.methode.editor.core

internal class EditorHistory(private val limits: EditorHistoryLimits) {
    data class State(
        val snapshot: EditorSnapshot,
        val textCharacters: Long = textLength(snapshot.document.root).toLong(),
    )

    private data class Entry(val before: State, val after: State) {
        val textCharacters: Long get() = before.textCharacters + after.textCharacters
    }

    private val undo = ArrayDeque<Entry>()
    private val redo = ArrayDeque<Entry>()
    private var retainedCharacters = 0L

    val size: Int get() = undo.size + redo.size
    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    fun record(before: State, after: State, joinPrevious: Boolean) {
        clearRedo()
        val previous = if (joinPrevious) undo.removeLastOrNull() else null
        retainedCharacters -= previous?.textCharacters ?: 0L
        addUndo(Entry(previous?.before ?: before, after))
        trim()
    }

    fun undo(): State? {
        val entry = undo.removeLastOrNull() ?: return null
        redo.addLast(entry)
        return entry.before
    }

    fun redo(): State? {
        val entry = redo.removeLastOrNull() ?: return null
        undo.addLast(entry)
        return entry.after
    }

    fun coalesce(): Boolean {
        if (undo.size < 2) return false
        val last = undo.removeLast()
        val previous = undo.removeLast()
        retainedCharacters -= last.textCharacters + previous.textCharacters
        addUndo(Entry(previous.before, last.after))
        trim()
        return true
    }

    fun clear() {
        undo.clear()
        redo.clear()
        retainedCharacters = 0L
    }

    fun rebase(transform: (State) -> State) {
        val rebased = undo.map { Entry(transform(it.before), transform(it.after)) }
        clear()
        rebased.forEach(::addUndo)
        trim()
    }

    private fun addUndo(entry: Entry) {
        undo.addLast(entry)
        retainedCharacters += entry.textCharacters
    }

    private fun clearRedo() {
        retainedCharacters -= redo.sumOf(Entry::textCharacters)
        redo.clear()
    }

    private fun trim() {
        while (size > limits.maxEntries || retainedCharacters > limits.maxRetainedTextCharacters) {
            // Drop the oldest undo or the farthest redo, preserving the next action.
            val removed = undo.removeFirstOrNull() ?: redo.removeFirst()
            retainedCharacters -= removed.textCharacters
        }
    }
}
