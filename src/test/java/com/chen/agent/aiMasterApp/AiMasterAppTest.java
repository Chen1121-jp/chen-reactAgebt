package com.chen.agent.aiMasterApp;

import cn.hutool.core.lang.UUID;
import com.chen.agent.exception.BaseResponse;
import com.chen.agent.prompt.TravelPlan;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
@Slf4j
class AiMasterAppTest {

    @Resource
    private AiMasterApp aiMasterApp;

    @Test
    void doChat(){
        String chatId = UUID.randomUUID().toString();
        String message = "我现在想去广东台山玩，但是我是学生，尽量便宜一点，同行三个人";
        BaseResponse<TravelPlan> stringBaseResponse = aiMasterApp.doChat(message, chatId);
        log.info("data:{}",stringBaseResponse);

    }

    @Test
    void doChatWithTool(){
        String chatId = UUID.randomUUID().toString();
        String message = "我现在想去广东省广州天河市游玩，但是我是学生，尽量便宜一点，同行三个人，完成规划之后，请发送邮件到邮箱：jianpeng879@gmail.com";
        BaseResponse<String> stringBaseResponse = aiMasterApp.doChatWithTool(message, chatId);
        log.info("data:{}",stringBaseResponse);

    }

}