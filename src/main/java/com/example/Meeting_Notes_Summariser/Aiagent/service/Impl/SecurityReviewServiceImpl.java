package com.example.Meeting_Notes_Summariser.Aiagent.service.Impl;

import com.example.Meeting_Notes_Summariser.Aiagent.Mapper.ReviewStateMapper;
import com.example.Meeting_Notes_Summariser.Aiagent.agent.SecurityReviewAgent;
import com.example.Meeting_Notes_Summariser.Aiagent.dataacess.repository.Impl.ReviewStateRepoImpl;
import com.example.Meeting_Notes_Summariser.Aiagent.dataacess.repository.ReviewStateRepo;
import com.example.Meeting_Notes_Summariser.Aiagent.dto.*;
import com.example.Meeting_Notes_Summariser.Aiagent.service.FileStorageService;
import com.example.Meeting_Notes_Summariser.Aiagent.service.PromptSerializer;
import com.example.Meeting_Notes_Summariser.Aiagent.service.SecurityReviewService;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.exception.ToolExecutionException;
import com.fasterxml.jackson.core.JsonProcessingException;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.*;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Slf4j
@Component
public class SecurityReviewServiceImpl implements SecurityReviewService {
    private final Executor executor;

    private final FileStorageService fileStorageService;
    private final SecurityReviewAgent securityReviewAgent;
    private final ReviewStateMapper reviewStateMapper;
    private final ReviewStateRepo reviewStateRepo;
    private final PromptSerializer promptSerializer;

    public SecurityReviewServiceImpl(@Qualifier("traceableAsyncExecutor") Executor executor, FileStorageService fileStorageService,
                                     SecurityReviewAgent securityReviewAgent,
                                     ReviewStateMapper reviewStateMapper, ReviewStateRepo reviewStateRepo, PromptSerializer promptSerializer) {
        this.executor = executor;
        this.fileStorageService = fileStorageService;
        this.securityReviewAgent = securityReviewAgent;
        this.reviewStateMapper = reviewStateMapper;
        this.reviewStateRepo = reviewStateRepo;
        this.promptSerializer = promptSerializer;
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
        saveReviewState(state);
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
            saveReviewState(state);

            AgentRunResult result=securityReviewAgent.execute(state);
            if (result.isPaused()){
                log.info("Agent paused at checkpoint={} for human approval",state.getCheckpoint());
//                Status already set by the Agent
                saveReviewState(state);
                return state;
            }
            if (result.isDone()){
                log.info("Agent Completed with final report for reviewId={}",state.getId());
                state.updateReportMarkdown(result.report());
                state.updateStatus(ReviewStatus.DONE);
                saveReviewState(state);
            }
        } catch (ToolExecutionException e) {
            state.updateStatus(ReviewStatus.ERROR);
            state.setErrorMessage("""
                    ### Review failed with tool calling exception!
                    **Tool:** %s
                    **Error:** %s  
                    Try again after fixing the issue (e.g., verify the file exists and is readable).
                    """.formatted(e.getToolName(), e.getCodeError()));
            log.error("Tool Execution error review id={}:{}",state.getId(),e.getMessage(),e);
            saveReviewState(state);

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
        var reviewState=loadReviewState(id);
        if (reviewState==null){
            throw new ResponseStatusException(NOT_FOUND);
        }
        return reviewStateMapper.toDto(reviewState);
    }



    @Override
    public String followUpWithVision(String id, String question) {

        return String.valueOf(securityReviewAgent.followUp(id,question));
    }



    private void saveReviewState(ReviewState state) {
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

    private ReviewState loadReviewState(String id) {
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

    /**
     * Handle approval or rejection with optional edits
     * Records the approval decision, applies edits if approved, and resumes execution
     */
    @Override
    public void approveWithEdits(String id, ApprovalRequest approvalRequest, ApprovalType approvalType) {
        ReviewState state = loadReviewState(id);
        if (state == null) {
            throw new ResponseStatusException(NOT_FOUND, "Review not found");
        }




        recordApprovalIntoState(id, approvalRequest, approvalType, state);

        if (!approvalRequest.approved()) {
            // Rejection: save state and mark as rejected
            checkStatusForApproval(approvalType, state);
            state.updateStatus(ReviewStatus.REJECTED);
            state.clearPendingApproval();
            saveReviewState(state);
            log.info("Review id={} rejected at checkpoint={}", id, state.getCheckpoint());
            return;
        }

        if (approvalRequest.edits() != null && !approvalRequest.edits().isEmpty()) {
            applyEditsToPrompt(state, approvalRequest.edits());
            log.info("Applied edits to prompt for reviewId={}", id);
        }

        state.archivePromptSnapshot(state.getCheckpoint().name());

        state.clearPendingApproval();
        saveReviewState(state);

        // Resume execution from next checkpoint
        log.info("Approval granted for reviewId={}, resuming execution", id);
        executeExisting(id);
    }



    private void recordApprovalIntoState(String id, ApprovalRequest approvalRequest, ApprovalType approvalType, ReviewState state) {
        ApprovalRequestData approvalRequestData=ApprovalRequestData.builder()
                .approved(approvalRequest.approved())
                .note(approvalRequest.note())
                .edits(approvalRequest.edits())
                .approvedAt(Instant.now())
                .checkpointName(state.getCheckpoint().name())
                .build();

        state.recordApproval(approvalType,approvalRequestData);
        log.info("Recorded approval for reviewId={} type={} approved={}",id,approvalType,approvalRequest.approved());
    }

    private void checkStatusForApproval(ApprovalType approvalType, ReviewState state) {
        if (approvalType==ApprovalType.DIAGRAM_CONFIRMATION && state.getStatus() !=ReviewStatus.PENDING_APPROVAL_DIAGRAM_EXTRACT){
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"To reject a diagram review"+
                    "status must be "+ReviewStatus.PENDING_APPROVAL_DIAGRAM_EXTRACT.name());
        }

        if (approvalType==ApprovalType.FINAL_REPORT_APPROVAL && state.getStatus() !=ReviewStatus.PENDING_APPROVAL_FINAL_REPORT){
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"To reject a bad diagram"+
                    "status must be "+ReviewStatus.PENDING_APPROVAL_FINAL_REPORT.name());
        }

    }

    /**
     * Apply human edits to the current prompt
     * Edits are merged as new UserMessages to maintain context history
     */
    private void applyEditsToPrompt(ReviewState state, Map<String, Object> edits) {

        try {
            // Deserialize current prompt
            Prompt prompt = promptSerializer.deserialize(state.getPromptSnapshot());
            List<Message> messages = new ArrayList<>(prompt.getInstructions());

            //Built edit message summarizing the changes
            StringBuilder editSummary = new StringBuilder("**Human Edits Applied**\n");
            for (Map.Entry<String, Object> edit: edits.entrySet()) {
                editSummary.append(String.format("- %s: %s\n", edit.getKey(), edit.getValue()));
            }

            // Append edit message to conversation
            messages.add(new UserMessage(editSummary.toString()));

            Prompt updatedPrompt = new Prompt(messages);
            String updatedSnapshot = promptSerializer.serialize(
                    updatedPrompt,
                    state.getId(),
                    state.getCheckpoint().name());

            state.setPromptSnapshot(updatedSnapshot);
            log.info("Applied {} edits to prompt for reviewId={}", edits.size(), state.getId());
        } catch (Exception e) {
            log.error("Failed to apply edits to prompt for reviewId={}: {}", state.getId(), e.getMessage(), e);
            throw new RuntimeException("Failed to apply approval edits", e);
        }

    }

    private void executeExisting(String id) {
        ReviewState state=loadReviewState(id);
        if (state!=null){
            executor.execute(()->runAgent(state));
        }else {
            log.warn("ReviewState not found for id: {}",id);
        }

    }

}
