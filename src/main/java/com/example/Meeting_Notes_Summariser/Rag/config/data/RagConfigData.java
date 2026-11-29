package com.example.Meeting_Notes_Summariser.Rag.config.data;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Data
@Configuration
@ConfigurationProperties(prefix = "app.rag")
public class RagConfigData {

    private boolean forceRebuild;
    private int topK;
    private int radius;
    private double similarityThreshold;
    private ChunkProperties chunk;
    private PdfProperties pdf;
    private RerankProperties rerankProperties;
    private QueryExpansionProperties queryExpander;
    public Map<String, String> synonyms;




    @Data
    public static class ChunkProperties  {
        private int size;
        private int minChunkSize;
        private int minChunkToEmbed;
        private int maxNumChunks;
        private boolean keepSeprator;
    }


    @Data
    public static class PdfProperties {
        private String mode;
        private String path;
        private int pagePerDocument;
        private boolean leftAlignment;
        private int numberOfTopTextLinesToDelete;
        private int numberOfBottomTextLinesToDelete;
    }

    @Data
    public static class QueryExpansionProperties{
        private int numberofqueries;
    }

    @Data
    public static class RerankProperties {
        private String url;
        private String apiKey;
        private String model;
        private int topN;
    }
}
