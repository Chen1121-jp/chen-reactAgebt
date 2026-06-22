package com.chen.agent.agent;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
class ChenManusTest {

    @Resource
    private ChenManus chenManus;

    @Test
    void run(){
        String userPrompt = """  
                我最近想去广东省台山市游玩几天，请选择经济一点的规划，之后的规划发送到我的邮箱：jianpeng879@gmail.com。
                """;
        String answer = chenManus.run(userPrompt);
        Assertions.assertNotNull(answer);
    }
}