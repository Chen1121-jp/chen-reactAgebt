package com.chen.agent.aiMasterApp;

import com.chen.agent.exception.BaseResponse;
import com.chen.agent.exception.ResultUtils;
import com.chen.agent.prompt.AgentPrompt;
import com.chen.agent.prompt.TravelPlan;
import com.chen.agent.rag.RagCustomAdvisorFactory;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AiMasterApp {
    private final ChatClient chatClient;
    @Resource
    private PgVectorStore pgVectorStore;

    @Resource
    private ToolCallback[] allTolls;
    // 2. 日志 Advisor（新增）
    SimpleLoggerAdvisor myloggerAdvisor = new SimpleLoggerAdvisor(
            request -> "AI Request: " + request.prompt().getUserMessage(),
            response -> "AI Response: " + response.getResult().getOutput().getText(),
            0
    );

    public AiMasterApp(ChatModel dashscopeChatModel, ChatMemoryRepository chatMemoryRepository){
        ChatMemory JdbcchatMemory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(chatMemoryRepository)
                .maxMessages(10)
                .build();
        chatClient=ChatClient.builder(dashscopeChatModel)
                .defaultSystem(AgentPrompt.SYSTEM_PROMPT)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(JdbcchatMemory).build(),
                        myloggerAdvisor)
                .build();
    }

    public BaseResponse<TravelPlan> doChat(String message, String chatId){
        TravelPlan entity = chatClient
                .prompt()
                .user(message)
                .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, chatId))
                .advisors(RagCustomAdvisorFactory.createRagCustomAdvisor(pgVectorStore))
                .toolCallbacks(allTolls)
                .call()
                .entity(TravelPlan.class);
        return ResultUtils.success(entity);
    }

    public BaseResponse<String> doChatWithTool(String message, String chatId){
        ChatResponse chatResponse = chatClient
                .prompt()
                .user(message)
                .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, chatId))
                .advisors(RagCustomAdvisorFactory.createRagCustomAdvisor(pgVectorStore))
                .toolCallbacks(allTolls)
                .call()
                .chatResponse();
        String text = chatResponse.getResult().getOutput().getText();
        return ResultUtils.success(text);
    }
}
