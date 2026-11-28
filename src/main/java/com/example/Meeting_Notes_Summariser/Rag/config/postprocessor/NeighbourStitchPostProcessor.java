package com.example.Meeting_Notes_Summariser.Rag.config.postprocessor;

import com.example.Meeting_Notes_Summariser.Rag.config.data.RagConfigData;
import com.example.Meeting_Notes_Summariser.Rag.config.data.RagConstants;
import com.example.Meeting_Notes_Summariser.Rag.config.postprocessor.record.Target;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.postretrieval.document.DocumentPostProcessor;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Adds neighbor chunks (chunk_index ± N) for each retrieved doc, by source.
 * Assumes metadata contains: source (String), chunk_index (Number/int).
 */

@Component
public class NeighbourStitchPostProcessor implements DocumentPostProcessor {

    private final VectorStore vectorStore;
    private final RagConfigData ragConfigData;

    public NeighbourStitchPostProcessor(@Qualifier("ragVectorStore")VectorStore vectorStore, RagConfigData ragConfigData) {
        this.vectorStore = vectorStore;
        this.ragConfigData = ragConfigData;
    }

    @Override
    public List<Document> process(Query query, List<Document> documents) {
        if(documents.isEmpty()){
            return documents;
        }

        Set<Target> targets=getTargetDocuments(documents);
        List<Document> neighbours= getNeighbourDocuments(targets);
        List<Document> merged=getMergeDocuments(neighbours);
        return dedupBySourceIndexPreserveOrder(merged);
    }



    private Set<Target> getTargetDocuments(List<Document> documents) {
        Set<Target> targets=new LinkedHashSet<>();

        for (var document:documents){
            String source=String.valueOf(document.getMetadata().get(RagConstants.SOURCE));
            Object indexobj=document.getMetadata().get(RagConstants.CHUNK_INDEX);
            if(source == null || indexobj== null){
                continue;
            }
            int index=(indexobj instanceof  Number) ? ((Number) indexobj).intValue()
                    : Integer.parseInt(String.valueOf(indexobj));

            for(int delta=1;delta<=ragConfigData.getRadius();delta++){
                targets.add(new Target(source,index-delta));
                targets.add(new Target(source,index+delta));
            }
        }
        return targets;
    }

    private List<Document> getNeighbourDocuments(Set<Target> targets) {
        List<Document> neigbhour=new ArrayList<>();
        for(var targetDocument:targets){
            var searchRequest=getSearchDocuments(targetDocument);
            var hits=vectorStore.similaritySearch(searchRequest);

            if (!hits.isEmpty()){
                neigbhour.addAll(hits);

            }

        }
        return neigbhour;
    }
}
