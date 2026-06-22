package com.chen.agent.rag;


import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

@Configuration
@Slf4j
public class AttRactionPgVectorStoreConfig {


    @Resource
    private AttractionPgSqlLoader attractionPgSqlLoader;
    @Resource
    private MyKeywordEnricher myKeywordEnricher;

    @Bean
    VectorStore pgVectorStore(EmbeddingModel dashscopeEmbeddingModel, JdbcTemplate jdbcTemplate){
        PgVectorStore pgVectorStore= PgVectorStore.builder(jdbcTemplate,dashscopeEmbeddingModel)
                .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
                .indexType(PgVectorStore.PgIndexType.HNSW)
                .initializeSchema(true)
                .schemaName("public")
                .vectorTableName("pgvectors_store")
                .dimensions(1024)
                .maxDocumentBatchSize(10000)
                .build();
        return pgVectorStore;
    }
    @Bean
    ApplicationRunner initVectorData(VectorStore pgVectorStore, JdbcTemplate jdbcTemplate) {
        return args -> {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM pgvectors_store", Integer.class);
            if (count != null && count > 0) {
                log.info("向量库已有 {} 条数据，跳过初始化", count);
                return;
            }
            List<Document> documents = attractionPgSqlLoader.loadFormPgsql();
            List<Document> enriched = myKeywordEnricher.enrichDocuments(documents);
            int batchSize = 10;
            for (int i = 0; i < enriched.size(); i += batchSize) {
                int end = Math.min(i + batchSize, enriched.size());
                List<Document> batch = enriched.subList(i, end);
                log.info("Adding documents batch {}/{}", (i / batchSize + 1),
                        (enriched.size() + batchSize - 1) / batchSize);
                pgVectorStore.add(batch);
            }
        };
    }
}
