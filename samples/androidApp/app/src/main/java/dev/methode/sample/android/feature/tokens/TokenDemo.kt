package dev.methode.sample.android.feature.tokens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.methode.token.compose.inlineTokens
import dev.methode.token.compose.rememberInlineTokenSupport
import dev.methode.token.core.InlineToken
import dev.methode.token.core.MarkdownLinkTokenCodec

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TokenDemoTab() {
    val initialText = "Insert a token and the field will immediately render its label."
    val state = rememberTextFieldState(initialText)
    val codec = remember { MarkdownLinkTokenCodec(setOf("ref")) }
    val support = rememberInlineTokenSupport(codec)
    val token = remember {
        InlineToken(
            label = "UserService",
            raw = "[UserService](ref://class/com.example.UserService)",
            payload = "ref://class/com.example.UserService",
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Tokens", style = MaterialTheme.typography.headlineSmall)
        Text(
            "The top field renders token labels in-place. The raw markdown stays visible below.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .inlineTokens(
                    support = support,
                    textProvider = { state.text },
                ),
            label = { Text("Text with inline token") },
            inputTransformation = support.inputTransformation,
            outputTransformation = support.outputTransformation,
            onTextLayout = support.onTextLayout,
        )
        Button(
            onClick = {
                insertToken(
                    state = state,
                    encodedToken = codec.encode(token),
                )
            },
        ) {
            Text("Insert token")
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Raw text", style = MaterialTheme.typography.titleMedium)
                Text(state.text.toString())
                Text("Detected tokens: ${support.parse(state.text.toString()).size}")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun insertToken(
    state: TextFieldState,
    encodedToken: String,
) {
    state.edit {
        val start = selection.min
        val end = selection.max
        replace(start, end, encodedToken)
        placeCursorAfterCharAt((start + encodedToken.length - 1).coerceAtLeast(0))
    }
}
