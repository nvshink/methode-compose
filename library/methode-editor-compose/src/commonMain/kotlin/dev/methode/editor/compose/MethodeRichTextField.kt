@file:OptIn(ExperimentalMethodeRichTextApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.methode.editor.compose

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.methode.editor.core.Bold
import dev.methode.editor.core.Italic
import dev.methode.editor.core.TextNode
import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * Editable inline stream with real, passive Compose chips and one shared text layout.
 *
 * Custom chips must declare their exact reserved size using [richTextInlineContent].
 * They must not contain focusable controls or pointer handlers. [singleLine] displays
 * existing newlines as spaces and converts newly typed line breaks to spaces.
 * [maxLines] bounds the scroll viewport, not the stored content.
 *
 * Experimental: touch selection handles and full device accessibility/IME validation
 * are still pending. Mouse drag, long press word selection and semantic selection
 * are provided. [onTextLayout] exposes the actual layout for geometry experiments.
 */
@ExperimentalMethodeRichTextApi
@Composable
public fun MethodeRichTextField(
    state: MethodeRichTextFieldState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textStyle: TextStyle = TextStyle.Default,
    inlineContent: MethodeRichTextInlineContent = richTextInlineContent {},
    markStyles: MethodeMarkStyles = MethodeMarkStyles(),
    singleLine: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: ((ImeAction) -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    decorationBox: @Composable (@Composable () -> Unit) -> Unit = { it() },
    selectionColor: Color = MethodeEditorDefaults.selectionColor,
    cursorColor: Color = textStyle.color.takeOrElse { Color.Black },
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    require(minLines > 0 && maxLines >= minLines)
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    val textMeasurer = rememberTextMeasurer()
    val platformClipboard = rememberBasicClipboardAdapter()
    SideEffect { state.shared.setPlatformClipboardAdapter(platformClipboard) }
    var focused by remember(state) { mutableStateOf(false) }
    var inputGeneration by remember(state) { mutableIntStateOf(0) }
    inputGeneration // Reconcile rejected native edits even when the session did not change.
    val value = state.inputValue
    val projection = richTextProjection(state.content, value, markStyles, singleLine)
    var geometry by remember(state) { mutableStateOf<RichTextFieldGeometry?>(null) }
    var origin by remember(state) { mutableStateOf(Offset.Zero) }
    var viewportWidth by remember { mutableIntStateOf(0) }
    val focusRequester = remember(state) { FocusRequester() }
    val inputCommands = remember(state) { NativeDocumentInputCommands() }
    val bringIntoView = remember(state) { BringIntoViewRequester() }
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    val active = enabled && state.editable
    val imeOptions = ImeOptions(
        singleLine = singleLine,
        capitalization = keyboardOptions.capitalization.takeUnless { it == KeyboardCapitalization.Unspecified } ?: KeyboardCapitalization.None,
        autoCorrect = keyboardOptions.autoCorrectEnabled ?: true,
        keyboardType = keyboardOptions.keyboardType.takeUnless { it == KeyboardType.Unspecified } ?: KeyboardType.Text,
        imeAction = keyboardOptions.imeAction.takeUnless { it == ImeAction.Unspecified } ?: if (singleLine) ImeAction.Done else ImeAction.Default,
        platformImeOptions = keyboardOptions.platformImeOptions,
        hintLocales = keyboardOptions.hintLocales ?: androidx.compose.ui.text.intl.LocaleList.Empty,
    )
    val latestGeometry by rememberUpdatedState(geometry)
    val latestValue by rememberUpdatedState(value)
    var menuRect by remember { mutableStateOf<Rect?>(null) }
    var cursorVisible by remember { mutableStateOf(true) }

    LaunchedEffect(focused, value.selection, value.composition, active) {
        cursorVisible = true
        while (focused && active) { delay(500); cursorVisible = !cursorVisible }
    }
    LaunchedEffect(value.selection, value.text, geometry, focused) {
        if (focused) geometry?.caret(value.selection.end)?.let { bringIntoView.bringIntoView(it) }
    }

    fun select(range: TextRange) {
        state.setSelection(range)
        inputGeneration++
    }
    fun keyboardAction(action: ImeAction) {
        if (onKeyboardAction != null) onKeyboardAction(action) else when (action) {
            ImeAction.Done -> { softwareKeyboard?.hide(); focusManager.clearFocus() }
            ImeAction.Next -> focusManager.moveFocus(FocusDirection.Next)
            ImeAction.Previous -> focusManager.moveFocus(FocusDirection.Previous)
            else -> Unit
        }
    }
    fun action(action: NativeDocumentInputAction) {
        if (!enabled) return
        state.finishComposition()
        when (action) {
            NativeDocumentInputAction.SelectAll -> select(TextRange(0, state.inputValue.text.length))
            NativeDocumentInputAction.Undo -> if (active) state.undo()
            NativeDocumentInputAction.Redo -> if (active) state.redo()
            NativeDocumentInputAction.Copy -> state.shared.performClipboardAction(action)
            NativeDocumentInputAction.Cut, NativeDocumentInputAction.Paste -> if (active) state.shared.performClipboardAction(action)
        }
        inputGeneration++
    }
    fun key(key: NativeDocumentInputKey, modifiers: NativeDocumentInputModifiers) {
        if (!enabled) return
        state.finishComposition()
        val current = state.inputValue
        val range = current.selection
        val text = current.text
        val layout = geometry
        when (key) {
            NativeDocumentInputKey.Enter -> if (active) {
                if (singleLine) keyboardAction(imeOptions.imeAction)
                else state.replaceSelection("\n")
            }
            NativeDocumentInputKey.Tab -> focusManager.moveFocus(if (modifiers.shift) FocusDirection.Previous else FocusDirection.Next)
            NativeDocumentInputKey.Backspace, NativeDocumentInputKey.Delete -> if (active) {
                val deletion = if (!range.collapsed) range else if (key == NativeDocumentInputKey.Backspace) {
                    TextRange(richPreviousBoundary(text, range.end), range.end)
                } else TextRange(range.end, richNextBoundary(text, range.end))
                if (!deletion.collapsed) state.deleteRange(deletion)
            }
            else -> {
                val head = range.end
                val target = when (key) {
                    NativeDocumentInputKey.ArrowUp, NativeDocumentInputKey.ArrowDown -> {
                        val caret = layout?.caret(head)
                        if (caret == null) head else {
                            val direction = if (key == NativeDocumentInputKey.ArrowUp) -1 else 1
                            layout.offsetAt(Offset(caret.left, caret.center.y + direction * (caret.height + 1f)))
                        }
                    }
                    else -> {
                        if (!range.collapsed && !modifiers.shift) {
                            if (key == NativeDocumentInputKey.ArrowLeft) range.min else range.max
                        } else if (modifiers.ctrl || modifiers.alt) {
                            richWordMove(text, head, key == NativeDocumentInputKey.ArrowRight, layout)
                        } else richHorizontalMove(text, head, key == NativeDocumentInputKey.ArrowRight, layout)
                    }
                }
                select(TextRange(if (modifiers.shift) range.start else target, target))
            }
        }
        inputGeneration++
    }

    val defaultChipStyle = LocalMethodeEditorChipStyle.current
    val inline = projection.chips.associate { position ->
        val chip = position.chip
        val renderer = inlineContent.renderer(chip)
        val labelStyle = textStyle.merge(TextStyle(fontWeight = defaultChipStyle.fontWeight, color = defaultChipStyle.contentColor))
        val measured = if (renderer == null) textMeasurer.measure(AnnotatedString(chip.label.ifEmpty { " " }), labelStyle, maxLines = 1) else null
        val size = renderer?.size?.invoke(chip) ?: with(density) {
            MethodeInlineElementSize(
                (measured!!.size.width.toDp() + defaultChipStyle.horizontalPadding * 2).toSp(),
                (measured.size.height.toDp() + defaultChipStyle.verticalPadding * 2).toSp(),
            )
        }
        val context = InlineElementContext(position.offset >= value.selection.min && position.offset < value.selection.max, active, focused)
        "rich-chip:${chip.id.value}" to InlineTextContent(size.placeholder()) {
            Box(Modifier.fillMaxSize().clearAndSetSemantics {}) {
                if (renderer != null) renderer.content(chip, context)
                else Box(Modifier.fillMaxSize().background(
                    if (context.selected) selectionColor else defaultChipStyle.backgroundColor,
                    RoundedCornerShape(defaultChipStyle.cornerRadius),
                ).padding(defaultChipStyle.horizontalPadding, defaultChipStyle.verticalPadding)) {
                    BasicText(chip.label, style = labelStyle, maxLines = 1)
                }
            }
        }
    }
    val displayText = buildAnnotatedString {
        var start = 0
        projection.chips.forEach { position ->
            append(projection.text.subSequence(start, position.offset))
            appendInlineContent("rich-chip:${position.chip.id.value}", "\uFFFC")
            start = position.offset + 1
        }
        append(projection.text.subSequence(start, projection.text.length))
        value.composition?.let { addStyle(SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline), it.min, it.max) }
    }
    val lineHeight = textMeasurer.measure(AnnotatedString("Hg"), textStyle).size.height.coerceAtLeast(1)
    val minimumHeight = with(density) { (lineHeight.toFloat() * if (singleLine) 1 else minLines).toDp() }
    val maximumHeight = if (singleLine) with(density) {
        maxOf(lineHeight.toFloat(), geometry?.layout?.size?.height?.toFloat() ?: 0f).toDp()
    } else if (maxLines == Int.MAX_VALUE) androidx.compose.ui.unit.Dp.Infinity else with(density) {
        (geometry?.layout?.takeIf { it.lineCount >= maxLines }?.getLineBottom(maxLines - 1) ?: (lineHeight.toFloat() * maxLines)).toDp()
    }

    Box(modifier.focusRequester(focusRequester).onFocusChanged {
        if (!it.hasFocus && focused) state.finishComposition()
        focused = it.hasFocus
    }.onPreviewKeyEvent { event ->
        if (!enabled || event.type != KeyEventType.KeyDown) false
        else if (event.isCtrlPressed || event.isMetaPressed) when (event.key) {
            Key.A -> { action(NativeDocumentInputAction.SelectAll); true }
            Key.C -> { action(NativeDocumentInputAction.Copy); true }
            Key.X -> { action(NativeDocumentInputAction.Cut); true }
            Key.V -> { action(NativeDocumentInputAction.Paste); true }
            Key.Z -> { action(if (event.isShiftPressed) NativeDocumentInputAction.Redo else NativeDocumentInputAction.Undo); true }
            Key.Y -> { action(NativeDocumentInputAction.Redo); true }
            Key.B -> { if (active) state.toggleMark(Bold); true }
            Key.I -> { if (active) state.toggleMark(Italic); true }
            else -> false
        } else {
            val mapped = when (event.key) {
                Key.DirectionLeft -> NativeDocumentInputKey.ArrowLeft
                Key.DirectionRight -> NativeDocumentInputKey.ArrowRight
                Key.DirectionUp -> NativeDocumentInputKey.ArrowUp
                Key.DirectionDown -> NativeDocumentInputKey.ArrowDown
                Key.Backspace -> NativeDocumentInputKey.Backspace
                Key.Delete -> NativeDocumentInputKey.Delete
                Key.Enter -> NativeDocumentInputKey.Enter
                else -> null
            }
            if (mapped == null || value.composition != null) false else {
                key(mapped, NativeDocumentInputModifiers(shift = event.isShiftPressed)); true
            }
        }
    }.focusable(enabled).semantics(mergeDescendants = true) {
        editableText = AnnotatedString(value.text)
        textSelectionRange = value.selection
        textCompositionRange = value.composition
        isEditable = active
        if (!enabled) disabled()
        contentDescription = state.content.joinToString("") { node -> when (node) {
            is TextNode -> node.text
            is dev.methode.editor.core.ChipNode -> node.label
            else -> ""
        } }
        setText { if (!active) false else { state.onInput(TextFieldValue(it.text, TextRange(it.length))); true } }
        insertTextAtCursor { if (!active) false else { state.replaceSelection(it.text); true } }
        setSelection { start, end, _ -> if (!enabled || start !in 0..value.text.length || end !in 0..value.text.length) false else { select(TextRange(start, end)); true } }
        copyText { if (!enabled) false else state.shared.performClipboardAction(NativeDocumentInputAction.Copy) }
        cutText { if (!active) false else state.shared.performClipboardAction(NativeDocumentInputAction.Cut) }
        pasteText { if (!active) false else state.shared.performClipboardAction(NativeDocumentInputAction.Paste) }
        requestFocus { if (!enabled) false else { focusRequester.requestFocus(); focused = true; true } }
        getTextLayoutResult { results -> geometry?.layout?.let { results.add(it); true } ?: false }
    }) {
        decorationBox {
            Box(Modifier.fillMaxWidth().heightIn(min = minimumHeight, max = maximumHeight.coerceAtLeast(minimumHeight))
                .onSizeChanged { viewportWidth = it.width }
                .then(if (singleLine) Modifier.horizontalScroll(horizontalScroll) else Modifier.verticalScroll(verticalScroll))) {
                if (value.text.isEmpty()) placeholder?.invoke()
                BasicText(displayText, style = textStyle, inlineContent = inline, softWrap = !singleLine,
                    onTextLayout = { result ->
                        geometry = RichTextFieldGeometry(result, projection.chips)
                        onTextLayout(result)
                    },
                    modifier = Modifier.widthIn(min = with(density) { viewportWidth.toDp() }).heightIn(min = minimumHeight)
                        .bringIntoViewRequester(bringIntoView).onGloballyPositioned { origin = it.localToWindow(Offset.Zero) }
                        .pointerInput(state, enabled) {
                            detectTapGestures(
                                onTap = { point -> if (enabled) {
                                    latestGeometry?.offsetAt(point)?.let { select(TextRange(it)) }
                                    focusRequester.requestFocus(); focused = true; inputCommands.revealKeyboard()
                                } },
                                onLongPress = { point -> if (enabled) {
                                    val layout = latestGeometry
                                    val offset = layout?.offsetAt(point)
                                    if (offset != null && latestValue.text.isNotEmpty()) {
                                        select(layout.layout.getWordBoundary(offset.coerceAtMost(latestValue.text.lastIndex)))
                                        focusRequester.requestFocus(); focused = true
                                        menuRect = layout.caret(offset).translate(origin)
                                    }
                                } },
                            )
                        }.pointerInput(state, enabled) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (!enabled || down.type != PointerType.Mouse) return@awaitEachGesture
                                val anchor = latestGeometry?.offsetAt(down.position) ?: 0
                                select(TextRange(anchor)); focusRequester.requestFocus(); focused = true
                                drag(down.id) { change ->
                                    latestGeometry?.offsetAt(change.position)?.let { select(TextRange(anchor, it)) }
                                    change.consume()
                                }
                            }
                        }.drawBehind {
                            if (!value.selection.collapsed) geometry?.layout?.let { result ->
                                drawPath(result.getPathForRange(value.selection.min, value.selection.max), selectionColor)
                            }
                        }.drawWithContent {
                            drawContent()
                            if (focused && active && value.selection.collapsed && cursorVisible) geometry?.caret(value.selection.end)?.let { caret ->
                                drawLine(cursorColor, Offset(caret.left, caret.top), Offset(caret.left, caret.bottom), 2.dp.toPx())
                            }
                        },
                )
            }
        }
        if (focused && active) NativeDocumentInputBridge(NativeDocumentInputState(
            commands = inputCommands, activeBlockId = basicTextHostId,
            text = value.text, selection = value.selection, composition = value.composition,
            documentSelection = true, // All geometry-sensitive keys are handled by our visible layout.
            caretRectInWindow = geometry?.caret(value.selection.end)?.translate(origin), focused = focused && active,
            onTextChange = { text, selection, composition ->
                if (active) state.onInput(TextFieldValue(if (singleLine) richSingleLineInput(value.text, text) else text, selection, composition))
                inputGeneration++
            },
            onSelectionChange = { if (enabled && value.composition == null) select(it) },
            onKey = ::key, onAction = ::action,
            onClipboardWrite = { cut, setData ->
                val copied = if (enabled && (!cut || active)) state.copySelection() else null
                if (copied == null || state.shared.hasCustomClipboardAdapter) false else {
                    copied.clipboardRepresentations().forEach { (mime, text) -> setData(mime, text) }; true
                }
            },
            onClipboardCutCommitted = { if (active) state.shared.deleteClipboardSelection() },
            onClipboardRead = { text, json, html -> if (active) {
                if (state.shared.hasCustomClipboardAdapter) state.shared.performClipboardAction(NativeDocumentInputAction.Paste)
                else state.paste(MethodeEditorClipboardContent(internalJson = json, plainText = text, html = html))
            } },
            onFocusChange = { next -> if (!next) state.finishComposition(); focused = next },
            imeOptions = imeOptions,
            onImeAction = ::keyboardAction,
            onShortcut = { shortcut -> if (active && shortcut in listOf("b", "i")) {
                state.toggleMark(if (shortcut == "b") Bold else Italic); true
            } else false },
        ))
        DocumentEditMenu(inputCommands, menuRect, !value.selection.collapsed,
            onDismiss = { menuRect = null }, onAction = { menuRect = null; action(it) })
    }
}

internal fun richPreviousBoundary(text: String, offset: Int): Int =
    richGraphemeBoundaries(text).lastOrNull { it < offset } ?: 0

internal fun richNextBoundary(text: String, offset: Int): Int =
    richGraphemeBoundaries(text).firstOrNull { it > offset } ?: text.length

/** Platform Unicode segmentation, including combining marks and emoji sequences. */
internal expect fun richGraphemeBoundaries(text: String): List<Int>

private fun richHorizontalMove(text: String, head: Int, right: Boolean, geometry: RichTextFieldGeometry?): Int {
    // Pick the adjacent visual caret on the same line, including bidi runs and chips.
    if (geometry == null) return if (right) richNextBoundary(text, head) else richPreviousBoundary(text, head)
    val current = geometry.caret(head)
    val line = geometry.layout.getLineForOffset(head)
    var best: Int? = null
    var distance = Float.POSITIVE_INFINITY
    for (offset in richGraphemeBoundaries(text)) {
        if (offset != head && geometry.layout.getLineForOffset(offset) == line) {
            val x = geometry.caret(offset).left - current.left
            if ((if (right) x > 0.1f else x < -0.1f) && abs(x) < distance) { best = offset; distance = abs(x) }
        }
    }
    return best ?: if (right) richNextBoundary(text, head) else richPreviousBoundary(text, head)
}

private fun richWordMove(text: String, head: Int, forward: Boolean, geometry: RichTextFieldGeometry?): Int {
    if (geometry == null || text.isEmpty()) return head
    var offset = head
    if (forward) {
        while (offset < text.length && text[offset].isWhitespace()) offset++
        if (offset == text.length) return offset
        if (text[offset] == '\uFFFC') return offset + 1
        return geometry.layout.getWordBoundary(offset).end.coerceAtLeast(richNextBoundary(text, offset))
    }
    while (offset > 0 && text[offset - 1].isWhitespace()) offset--
    if (offset == 0) return 0
    if (text[offset - 1] == '\uFFFC') return offset - 1
    return geometry.layout.getWordBoundary(richPreviousBoundary(text, offset)).start
}

internal fun richSingleLineInput(old: String, next: String): String {
    val (start, oldEnd, newEnd) = richTextDelta(old, next)
    return old.substring(0, start) + next.substring(start, newEnd).replace('\n', ' ').replace('\r', ' ') + old.substring(oldEnd)
}
