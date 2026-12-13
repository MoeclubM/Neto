//! One Markdown interpretation for the native update and announcement dialogs.
use pulldown_cmark::{Event, Parser, Tag, TagEnd, TextMergeStream};
use regex::Regex;
use serde::Serialize;
use std::sync::LazyLock;

#[derive(Default, Serialize)]
pub struct Run {
    pub text: String,
    pub heading: bool,
    pub bold: bool,
    pub italic: bool,
    pub code: bool,
    pub link: Option<String>,
}

// Older panels send HTML paragraphs. Keep their line breaks without passing
// untrusted HTML through to a platform renderer.
fn html_text(raw: &str) -> String {
    static BREAK: LazyLock<Regex> =
        LazyLock::new(|| Regex::new(r"(?i)<(?:br\s*/?|/p|/div|/li)>").unwrap());
    static TAG: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"<[^>]+>").unwrap());
    TAG.replace_all(&BREAK.replace_all(raw, "\n"), "")
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
}

pub fn parse(source: &str) -> Vec<Run> {
    let mut runs = Vec::new();
    let mut lists = Vec::new();
    let mut heading = false;
    let mut code_block = false;
    let mut bold = 0;
    let mut italic = 0;
    let mut link = None;
    let mut spacing = 0;

    for event in TextMergeStream::new(Parser::new(source)) {
        let inline_code = matches!(&event, Event::Code(_));
        let text = match event {
            Event::Start(Tag::Item) => {
                let mut marker = "    ".repeat(lists.len().saturating_sub(1));
                if let Some(Some(number)) = lists.last_mut() {
                    marker.push_str(&format!("{number}. "));
                    *number += 1;
                } else {
                    marker.push_str("• ");
                }
                marker
            }
            Event::Start(Tag::BlockQuote(_)) => "│ ".to_string(),
            Event::Start(tag) => {
                match tag {
                    Tag::Heading { .. } => heading = true,
                    Tag::Strong => bold += 1,
                    Tag::Emphasis => italic += 1,
                    Tag::CodeBlock(_) => code_block = true,
                    Tag::List(start) => {
                        if !lists.is_empty() {
                            spacing = 1;
                        }
                        lists.push(start);
                    }
                    Tag::Link { dest_url, .. } => {
                        link = reqwest::Url::parse(&dest_url)
                            .ok()
                            .filter(|url| matches!(url.scheme(), "http" | "https"))
                            .map(|url| url.to_string());
                    }
                    _ => {}
                }
                continue;
            }
            Event::End(tag) => {
                match tag {
                    TagEnd::Strong => bold -= 1,
                    TagEnd::Emphasis => italic -= 1,
                    TagEnd::Link => link = None,
                    TagEnd::Heading(_) => heading = false,
                    TagEnd::CodeBlock => code_block = false,
                    TagEnd::List(_) => {
                        lists.pop();
                    }
                    _ => {}
                }
                if matches!(
                    tag,
                    TagEnd::Paragraph
                        | TagEnd::Heading(_)
                        | TagEnd::Item
                        | TagEnd::List(_)
                        | TagEnd::CodeBlock
                        | TagEnd::HtmlBlock
                ) {
                    spacing = if lists.is_empty() { 2 } else { 1 };
                }
                continue;
            }
            Event::Text(text) | Event::Code(text) => text.into_string(),
            Event::SoftBreak | Event::HardBreak => "\n".to_string(),
            Event::Rule => "────────\n".to_string(),
            Event::Html(raw) | Event::InlineHtml(raw) => html_text(&raw),
            _ => continue,
        };
        if text.is_empty() {
            continue;
        }
        if spacing > 0 && !runs.is_empty() {
            runs.push(Run {
                text: "\n".repeat(spacing),
                ..Run::default()
            });
        }
        spacing = 0;
        runs.push(Run {
            text,
            heading,
            bold: bold > 0 || heading,
            italic: italic > 0,
            code: code_block || inline_code,
            link: link.clone(),
        });
    }
    runs
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn release_notes() {
        let runs = parse(
            "## 更新内容\n\n- **AnyTLS** 优化\n- [提交](https://github.com/a/b)\n\n3. `Linux`",
        );
        let text: String = runs.iter().map(|r| r.text.as_str()).collect();
        assert_eq!(text, "更新内容\n\n• AnyTLS 优化\n• 提交\n\n3. Linux");
        assert!(runs[0].heading);
        assert!(runs.iter().any(|r| r.bold && r.text == "AnyTLS"));
        assert!(runs.iter().any(|r| r.code && r.text == "Linux"));
        assert!(runs.iter().any(|r| {
            r.text == "提交" && r.link.as_deref() == Some("https://github.com/a/b")
        }));
    }

    #[test]
    fn announcements() {
        let runs = parse("<p>一<br/>二 &amp; 三</p>\n\n[说明](file:///tmp/a)\n下一行");
        assert!(runs.iter().all(|r| r.link.is_none()));
        let text: String = runs.iter().map(|r| r.text.as_str()).collect();
        assert!(text.contains("一\n二 & 三"));
        assert!(text.ends_with("说明\n下一行"));
    }

    #[test]
    fn long_notes_keep_the_last_section() {
        let notes = "- **标题** 内容\n".repeat(500) + "\n## Linux 打包";
        let runs = parse(&notes);
        assert_eq!(runs.iter().filter(|r| r.text == "标题" && r.bold).count(), 500);
        assert!(runs.last().is_some_and(|r| r.heading && r.text == "Linux 打包"));
    }
}
