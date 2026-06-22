package com.chen.agent.rag;

import com.chen.agent.prompt.AgentPrompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;

public class ContextualQueryAugmenterFactory {
    public static ContextualQueryAugmenter createInstance() {
        return ContextualQueryAugmenter.builder()
                .allowEmptyContext(true)
                .emptyContextPromptTemplate(AgentPrompt.emptyContextPromptTemplate)
                .build();
    }
}
