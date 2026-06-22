package com.chen.agent.tools;

import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class WeatherTool {

    private static final String MCP_BASE_URL = "https://dashscope.aliyuncs.com/api/v1/mcps/market-cmapi00074002/mcp";

    private final String apiKey;

    public WeatherTool(String apiKey) {
        this.apiKey = apiKey;
    }

    @Tool(description = "Get 15-day forecast of target city, including daily weather, temp range, wind info, sunrise & sunset for travel schedule and outfit preparation.")
    public String getCity15DayForecast(
            @ToolParam(description = "City Name") String city) {
        Map<String, Object> arguments = new HashMap<>();
        arguments.put("city", city);

        Map<String, Object> params = new HashMap<>();
        params.put("name", "城市15日预报");
        params.put("arguments", arguments);

        Map<String, Object> bodyMap = new HashMap<>();
        bodyMap.put("jsonrpc", "2.0");
        bodyMap.put("id", UUID.randomUUID().toString());
        bodyMap.put("method", "tools/call");
        bodyMap.put("params", params);

        try {
            String response = HttpUtil.createPost(MCP_BASE_URL)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .body(JSONUtil.toJsonStr(bodyMap))
                    .timeout(30000)
                    .execute()
                    .body();

            JSONObject jsonObject = JSONUtil.parseObj(response);

            if (jsonObject.containsKey("error")) {
                return "Error querying weather: " + jsonObject.getJSONObject("error").getStr("message", "unknown error");
            }

            JSONObject result = jsonObject.getJSONObject("result");
            if (result != null && result.containsKey("content")) {
                Object content = result.get("content");
                return content.toString();
            }

            return response;
        } catch (Exception e) {
            return "Error querying weather: " + e.getMessage();
        }
    }
}
