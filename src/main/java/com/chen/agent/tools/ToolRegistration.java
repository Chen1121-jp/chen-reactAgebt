package com.chen.agent.tools;

import org.springframework.ai.support.ToolCallbacks;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.mail.javamail.JavaMailSender;

@Configuration
public class ToolRegistration {
    @Value("${search-api.api-key}")
    private String searchApiKey;

    @Value("${spring.ai.dashscope.api-key}")
    private String weatherApiKey;

    @Value("${spring.mail.username}")
    private String mailUsername;

    @Autowired
    private JavaMailSender mailSender;

    @Bean
    public ToolCallback[] allTolls(){
        WebSearchTool webSearchTool = new WebSearchTool(searchApiKey);
        EmailTool emailTool = new EmailTool(mailSender, mailUsername);
        WeatherTool weatherTool = new WeatherTool(weatherApiKey);
        TerminateTool terminateTool = new TerminateTool();
        return ToolCallbacks.from(webSearchTool, emailTool, weatherTool, terminateTool);
    }
}
