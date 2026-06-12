package dev.methode.sample.android

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.methode.sample.android.feature.editor.RichTextEditorTab
import dev.methode.sample.android.feature.markdown.MarkdownFileEditorTab
import dev.methode.sample.android.feature.tokens.TokenDemoTab

private enum class DemoTab(
    val title: String,
) {
    Tokens("Tokens"),
    Editor("Editor"),
    Markdown("Markdown"),
}

@Composable
fun DemoApp() {
    var selectedTab by rememberSaveable { mutableStateOf(DemoTab.Tokens) }

    Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryScrollableTabRow(selectedTabIndex = selectedTab.ordinal) {
                DemoTab.entries.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = { Text(tab.title) },
                    )
                }
            }

            when (selectedTab) {
                DemoTab.Tokens -> TokenDemoTab()
                DemoTab.Editor -> RichTextEditorTab()
                DemoTab.Markdown -> MarkdownFileEditorTab()
            }
        }
    }
}
