package com.example.Meeting_Notes_Summariser.Aiagent.dataacess.helper;

import com.example.Meeting_Notes_Summariser.Aiagent.dataacess.repository.ReviewStateRepo;
import com.example.Meeting_Notes_Summariser.Aiagent.dto.ReviewState;
import com.fasterxml.jackson.core.JsonProcessingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ReviewStateRepositoryHelper {

    private final ReviewStateRepo reviewStateRepo;

    public ReviewStateRepositoryHelper(ReviewStateRepo reviewStateRepo) {
        this.reviewStateRepo = reviewStateRepo;
    }

    public void saveReviewState(ReviewState state) {
        try {
            int updated=reviewStateRepo.upsertReviewState(state);
            if (updated>0){
                log.info("Saved ReviewState id={} status={} checkpoint={}",state.getId(),state.getStatus(),state.getCheckpoint());
            }
        } catch (JsonProcessingException e) {
            log.error("Failed to SAve ReviewState id={} status={}",state.getId(),e.getMessage(),e);
            throw new RuntimeException("Failed to persist review state",e);
        }
    }

    public ReviewState loadReviewState(String id) {
        try {
            return  reviewStateRepo.getReviewStateById(id);
        }catch (EmptyResultDataAccessException e){
            log.warn("ReviewState not found for id={}",id);
            return null;
        }catch (Exception e){
            log.error("Failed to load ReviewState={} :{} ",id,e.getMessage(),e);
            throw new RuntimeException("Failed to load review state",e);
        }
    }
}
