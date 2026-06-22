package com.chen.agent.rag;

import jakarta.annotation.Resource;
import org.springframework.ai.document.Document;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class AttractionPgSqlLoader {

    @Resource
    private JdbcTemplate jdbcTemplate;

    public List<Document> loadFormPgsql(){
        String sql = """
              SELECT name, city, destination, price_note,opening_hours_text,
                     address, latitude, longitude, ticket_price,extra_info
              FROM attraction_details
              WHERE is_active = true
              """;
        return jdbcTemplate.query(sql,(rs,rowNum)->{
            String text=String.format("【%s】%s。票价：%s。开放时间：%s。地址：%s",
                    rs.getString("name"),
                    rs.getString("city"),
                    rs.getString("price_note"),
                    rs.getString("opening_hours_text"),
                    rs.getString("address"));
            // 构建 metadata
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("city", rs.getString("city"));
            Object latitude = rs.getObject("latitude");
            if (latitude != null) {
                metadata.put("latitude", latitude);
            }

            Object longitude = rs.getObject("longitude");
            if (longitude != null) {
                metadata.put("longitude", longitude);
            }

            Object ticketPrice = rs.getObject("ticket_price");
            if (ticketPrice != null) {
                metadata.put("ticket_price", ticketPrice);
            }

            return new Document(text, metadata);
        });
    }


}
