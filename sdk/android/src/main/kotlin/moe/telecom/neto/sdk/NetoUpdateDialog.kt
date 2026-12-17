package moe.telecom.neto.sdk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import org.json.JSONObject

@Composable
fun NetoMarkdown(source: String) {
    val primary = MaterialTheme.colorScheme.primary
    val content = remember(source, primary) {
        val runs = NetoBridge.call("markdown_runs", JSONObject().put("text", source)).getJSONArray("result")
        val links = TextLinkStyles(style = SpanStyle(color = primary, textDecoration = TextDecoration.Underline))
        buildAnnotatedString {
            for (i in 0 until runs.length()) {
                val run = runs.getJSONObject(i)
                val style = SpanStyle(
                    fontSize = if (run.getBoolean("heading")) 1.15.em else 1.em,
                    fontWeight = if (run.getBoolean("bold")) FontWeight.Bold else null,
                    fontStyle = if (run.getBoolean("italic")) FontStyle.Italic else null,
                    fontFamily = if (run.getBoolean("code")) FontFamily.Monospace else null,
                )
                withStyle(style) {
                    val text = run.getString("text")
                    if (run.isNull("link")) {
                        append(text)
                    } else {
                        withLink(LinkAnnotation.Url(run.getString("link"), links)) { append(text) }
                    }
                }
            }
        }
    }
    Text(
        text = content,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Start,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun NetoUpdateDialog(
    show: Boolean,
    title: String,
    version: String,
    notes: String,
    downloadStatus: String?,
    percent: Int?,
    error: String?,
    onDismissRequest: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    NetoDialog(show = show, title = title, onDismissRequest = onDismissRequest, scrollContent = false) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Reserve the action row first. Only the body can grow or scroll.
            key(version, downloadStatus != null, error) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (downloadStatus != null) {
                        Box(
                            Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        ) {
                            Box(
                                Modifier.fillMaxWidth((percent ?: 8).coerceIn(4, 100) / 100f)
                                    .height(6.dp).background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        Text(downloadStatus, style = MaterialTheme.typography.bodyMedium)
                    } else if (!error.isNullOrBlank()) {
                        Text("下载失败：$error", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                    Text(version, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    if (notes.isNotBlank()) NetoMarkdown(notes)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), content = actions)
        }
    }
}
