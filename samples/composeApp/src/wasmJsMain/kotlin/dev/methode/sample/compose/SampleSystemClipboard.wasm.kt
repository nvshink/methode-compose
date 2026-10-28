@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.methode.sample.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.methode.editor.compose.MethodeEditorClipboardContent

private class BrowserSampleSystemClipboard : SampleSystemClipboard {
    override fun writeText(text: String) {
        error("The browser clipboard requires an asynchronous user gesture")
    }

    override fun readText(): String? = null
}

@Composable
internal actual fun rememberSampleSystemClipboard(): SampleSystemClipboard =
    remember { BrowserSampleSystemClipboard() }

private fun writeBrowserClipboard(text: String, html: String?, json: String?, complete: (Boolean) -> Unit): Unit = js("""{
    if (!navigator.clipboard) { complete(false); return; }
    try {
    const data = {'text/plain': new Blob([text], {type: 'text/plain'})};
    if (html && typeof ClipboardItem !== 'undefined' && typeof ClipboardItem.supports === 'function' && ClipboardItem.supports('text/html')) data['text/html'] = new Blob([html], {type: 'text/html'});
    const type = 'web application/x-methode+json';
    if (json && typeof ClipboardItem !== 'undefined' && typeof ClipboardItem.supports === 'function' && ClipboardItem.supports(type)) data[type] = new Blob([json], {type: 'application/x-methode+json'});
    const write = typeof ClipboardItem !== 'undefined' && navigator.clipboard.write
        ? navigator.clipboard.write([new ClipboardItem(data)]) : navigator.clipboard.writeText(text);
    write.then(() => complete(true)).catch(() => complete(false));
    } catch (_) { complete(false); }
}""")

private fun readBrowserClipboard(complete: (String, String?, String?) -> Unit, fail: () -> Unit): Unit = js("""{
    if (!navigator.clipboard) { fail(); return; }
    try {
    if (!navigator.clipboard.read) {
        if (navigator.clipboard.readText) navigator.clipboard.readText().then(text => complete(text, null, null)).catch(() => fail());
        else fail();
        return;
    }
    navigator.clipboard.read().then(async items => {
        const item = items[0]; if (!item) { fail(); return; }
        const get = async type => item.types.includes(type) ? await (await item.getType(type)).text() : null;
        const text = await get('text/plain');
        const json = await get('web application/x-methode+json') || await get('application/x-methode+json');
        const html = await get('text/html');
        if (text === null && json === null && html === null) { fail(); return; }
        complete(text || '', json, html);
    }).catch(() => fail());
    } catch (_) { fail(); }
}""")

internal actual fun writeSampleAsyncClipboard(content: MethodeEditorClipboardContent, complete: (Boolean) -> Unit) =
    writeBrowserClipboard(content.plainText, content.html, content.internalJson, complete)

internal actual fun readSampleAsyncClipboard(complete: (MethodeEditorClipboardContent?) -> Unit) =
    readBrowserClipboard({ text, json, html -> complete(MethodeEditorClipboardContent(json, text, html = html)) }, { complete(null) })
