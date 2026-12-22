package com.example.Meeting_Notes_Summariser.Aiagent.service.Impl;

import com.example.Meeting_Notes_Summariser.Aiagent.Mapper.ReviewStateMapper;
import com.example.Meeting_Notes_Summariser.Aiagent.agent.SecurityReviewAgent;
import com.example.Meeting_Notes_Summariser.Aiagent.dto.ReviewDto;
import com.example.Meeting_Notes_Summariser.Aiagent.dto.ReviewState;
import com.example.Meeting_Notes_Summariser.Aiagent.dto.ReviewStatus;
import com.example.Meeting_Notes_Summariser.Aiagent.service.FileStorageService;
import com.example.Meeting_Notes_Summariser.Aiagent.service.SecurityReviewService;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.exception.ToolExecutionException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.*;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Slf4j
@Component
public class SecurityReviewServiceImpl implements SecurityReviewService {
    private final Executor executor;
    private final Map<String,ReviewState> reviewStore=new ConcurrentHashMap<>();
    private final FileStorageService fileStorageService;
    private final SecurityReviewAgent securityReviewAgent;
    private final ReviewStateMapper reviewStateMapper;

    public SecurityReviewServiceImpl(@Qualifier("traceableAsyncExecutor") Executor executor, FileStorageService fileStorageService,
                                     SecurityReviewAgent securityReviewAgent,
                                     ReviewStateMapper reviewStateMapper) {
        this.executor = executor;
        this.fileStorageService = fileStorageService;
        this.securityReviewAgent = securityReviewAgent;
        this.reviewStateMapper = reviewStateMapper;
    }

    @Override
    public String enqueueAndExecute(MultipartFile diagram) {
        String reviewId = UUID.randomUUID().toString();
        String fileName = fileStorageService.save(diagram);
        var state = ReviewState.builder()
                .id(reviewId)
                .status(ReviewStatus.QUEUED)
                .fileName(fileName)
                .build();
        reviewStore.put(reviewId,state);
        log.info("Enqueued security review id={} for file={}. Triggering agent!", reviewId, fileName);
        executor.execute(() -> {
            try {
                ReviewState newState = runAgent(state);
                log.info("Completed security review id={} with status={}", reviewId, newState.getStatus());
            } catch (Exception e) {
                log.error("Security review id={} failed with exception={}", reviewId, e.getMessage(), e);
            }
        });

        return reviewId;
    }

    private ReviewState runAgent(ReviewState state) {
        try {
            log.info("Starting Security review agent for reviewId={} on file={}",state.getId(),state.getFileName());
            state.updateStatus(ReviewStatus.RUNNING);
            String report=securityReviewAgent.execute(state);
            log.info("Final report:{}",report);
            state.updateReportMarkdown(report);
            state.updateStatus(ReviewStatus.DONE);
        } catch (ToolExecutionException e) {
            state.updateStatus(ReviewStatus.ERROR);
            state.setErrorMessage("""
                    ### Review failed with tool calling exception!
                    **Tool:** %s
                    **Error:** %s  
                    Try again after fixing the issue (e.g., verify the file exists and is readable).
                    """.formatted(e.getToolName(), e.getCodeError()));

        }catch (Exception e){
            log.error("Security review failed for reviewId={}",
                    state.getId(), e);

            state.updateStatus(ReviewStatus.ERROR);
            state.setErrorMessage("Unknown exception :" + e.getMessage());
        }
        return state;

    }

    @Override
    public ReviewDto getSecurityReview(String id) {
        var reviewState=reviewStore.get(id);
        if (reviewState==null){
            throw new ResponseStatusException(NOT_FOUND);
        }
        return reviewStateMapper.toDto(reviewState);
    }
    @Override
    public String followUpWithVision(String id, String question) {

        return String.valueOf(securityReviewAgent.followUp(id,question));
    }
}
