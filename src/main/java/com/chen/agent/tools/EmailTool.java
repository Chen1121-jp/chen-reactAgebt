package com.chen.agent.tools;

import com.vladsch.flexmark.html.HtmlRenderer;
import com.vladsch.flexmark.parser.Parser;
import com.vladsch.flexmark.util.data.MutableDataSet;
import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

@Slf4j
public class EmailTool {

    private final JavaMailSender mailSender;
    private final String defaultFrom;

    /** Flexmark 配置：一次初始化，全局复用 */
    private static final MutableDataSet MARKDOWN_OPTIONS = new MutableDataSet();
    private static final Parser MARKDOWN_PARSER;
    private static final HtmlRenderer HTML_RENDERER;

    static {
        MARKDOWN_OPTIONS.set(Parser.EXTENSIONS, java.util.Arrays.asList(
                com.vladsch.flexmark.ext.tables.TablesExtension.create(),
                com.vladsch.flexmark.ext.gfm.strikethrough.StrikethroughExtension.create(),
                com.vladsch.flexmark.ext.gfm.tasklist.TaskListExtension.create(),
                com.vladsch.flexmark.ext.emoji.EmojiExtension.create(),
                com.vladsch.flexmark.ext.autolink.AutolinkExtension.create()
        ));
        MARKDOWN_PARSER = Parser.builder(MARKDOWN_OPTIONS).build();
        HTML_RENDERER = HtmlRenderer.builder(MARKDOWN_OPTIONS).build();
    }

    public EmailTool(JavaMailSender mailSender, String defaultFrom) {
        this.mailSender = mailSender;
        this.defaultFrom = defaultFrom;
    }

    /**
     * 将 markdown 文本转为 HTML（纯内存操作，不落盘）
     */
    private String markdownToHtml(String markdown) {
        return HTML_RENDERER.render(MARKDOWN_PARSER.parse(markdown));
    }

    /**
     * 发送 Markdown 格式邮件 —— AI 直接传入 markdown 内容，
     * 工具内部自动转为 HTML 邮件发送，全程内存操作，无需保存文件。
     */
    @Tool(description = """
            Send a Markdown-formatted HTML email.
            The content parameter accepts standard Markdown text (supports tables, task lists,
            strikethrough, emoji, and other extended syntax). The tool auto-converts it to
            a well-styled HTML email before sending.""")
    public String sendEmail(
            @ToolParam(description = "Recipient email address") String to,
            @ToolParam(description = "Email subject") String subject,
            @ToolParam(description = "Email body in Markdown format. Supports headings, lists, tables, bold, links, emoji, etc.") String content) {

        try {
            String htmlBody = markdownToHtml(content);

            String wrappedHtml = """
                    <div style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                                max-width: 680px; margin: 0 auto; padding: 20px; color: #333; line-height: 1.7;">
                        %s
                    </div>
                    """.formatted(htmlBody);

            MimeMessageHelper helper = new MimeMessageHelper(mailSender.createMimeMessage(), true, "UTF-8");
            helper.setFrom(defaultFrom);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(wrappedHtml, true);

            mailSender.send(helper.getMimeMessage());
            log.info("Markdown 邮件发送成功 → 收件人: {}", to);
            return "邮件发送成功！收件人: " + to;

        } catch (MessagingException e) {
            log.error("构建邮件失败: {}", e.getMessage(), e);
            return "邮件构建失败: " + e.getMessage();
        } catch (Exception e) {
            log.error("发送邮件失败: {}", e.getMessage(), e);
            return "邮件发送失败: " + e.getMessage();
        }
    }
}
