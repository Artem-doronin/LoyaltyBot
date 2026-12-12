package com.example.LoyaltyBot.service.campaign;

import com.example.LoyaltyBot.dto.campaign.AttachmentFormDto;
import com.example.LoyaltyBot.dto.campaign.CampaignDetailsDto;
import com.example.LoyaltyBot.dto.campaign.CampaignFormDto;
import com.example.LoyaltyBot.dto.campaign.CampaignListItemDto;
import com.example.LoyaltyBot.entity.campaigns.*;
import com.example.LoyaltyBot.exception.ValidationException;
import com.example.LoyaltyBot.mapper.CampaignMapper;
import com.example.LoyaltyBot.repository.OutboxMessageRepository;
import com.example.LoyaltyBot.repository.campaign.CampaignAttachmentRepository;
import com.example.LoyaltyBot.repository.campaign.CampaignExecutionRepository;
import com.example.LoyaltyBot.repository.campaign.CampaignMessageRepository;
import com.example.LoyaltyBot.repository.campaign.CampaignRepository;
import com.example.LoyaltyBot.util.AudienceParamsValidator;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;


import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class CampaignAdminServiceImpl implements CampaignAdminService {

    private final CampaignRepository campaignRepository;
    private final CampaignMessageRepository messageRepository;
    private final CampaignAttachmentRepository attachmentRepository;
    private final CampaignExecutionRepository executionRepository;
    private final OutboxMessageRepository outboxRepository;
    private final CampaignService campaignService;
    private final AudienceParamsValidator paramsValidator;
    private final CampaignMapper campaignMapper;
    private final JsonMapper jsonMapper;

    @Override
    @Transactional(readOnly = true)
    public List<CampaignListItemDto> findAllForList() {
        return campaignRepository.findAll().stream()
                .map(campaignMapper::toListItem)
                .toList();
    }

    @Override
    public CampaignFormDto newForm() {
        CampaignFormDto dto = new CampaignFormDto();
        dto.setScheduleType(ScheduleType.ONE_TIME);
        dto.setAudienceType(AudienceType.ALL_CLIENTS);
        dto.setChannel(Channel.TELEGRAM);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public CampaignFormDto findForm(Long id) {
        Campaign c = campaignRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Campaign not found: " + id));

        CampaignFormDto dto = new CampaignFormDto();
        dto.setId(c.getId());
        dto.setName(c.getName());
        dto.setScheduleType(c.getScheduleType());
        dto.setSendAt(c.getSendAt().atZone(ZoneId.systemDefault()).toLocalDateTime());
        dto.setCronExpression(c.getCronExpression());
        dto.setAudienceType(c.getAudienceType());
        dto.setAudienceParams(c.getAudienceParams());

        messageRepository.findByCampaignId(id).ifPresent(m -> {
            dto.setMessageText(m.getText());
            dto.setChannel(m.getChannel());
            dto.setAttachments(attachmentRepository
                    .findByCampaignMessageIdOrderBySortOrderAsc(m.getId())
                    .stream()
                    .map(campaignMapper::toAttachmentForm)
                    .toList());
        });
        return dto;
    }

    @Override
    @Transactional
    public Long save(CampaignFormDto dto) {
        parseAudienceParamsJson(dto);
        paramsValidator.validate(dto.getAudienceType(), dto.getAudienceParams());
        validateSchedule(dto);
        parseAttachmentsJson(dto);

        Campaign c = dto.getId() != null
                ? campaignRepository.findById(dto.getId())
                .orElseThrow(() -> new EntityNotFoundException("Campaign not found: " + dto.getId()))
                : new Campaign();

        Instant sendAtInstant = dto.getSendAt().atZone(ZoneId.systemDefault()).toInstant();

        c.setName(dto.getName());
        c.setScheduleType(dto.getScheduleType());
        c.setSendAt(sendAtInstant);
        c.setCronExpression(dto.getCronExpression());
        c.setAudienceType(dto.getAudienceType());
        c.setAudienceParams(dto.getAudienceParams());

        if (c.getId() == null) {
            c.setStatus(CampaignStatus.DRAFT);
            c.setCreatedAt(Instant.now());
        }
        c.setUpdatedAt(Instant.now());

        Campaign saved = campaignRepository.save(c);
        Long campaignId = saved.getId();

        CampaignMessage message = messageRepository.findByCampaignId(campaignId)
                .orElseGet(() -> {
                    CampaignMessage m = new CampaignMessage();
                    m.setCampaignId(campaignId);
                    return m;
                });
        message.setText(dto.getMessageText());
        message.setChannel(dto.getChannel());
        CampaignMessage savedMessage = messageRepository.save(message);

        attachmentRepository.deleteAll(
                attachmentRepository.findByCampaignMessageIdOrderBySortOrderAsc(savedMessage.getId()));

        int order = 0;
        for (AttachmentFormDto af : dto.getAttachments()) {
            CampaignAttachment a = new CampaignAttachment();
            a.setCampaignMessageId(savedMessage.getId());
            a.setFileId(af.fileId());
            a.setFileUrl(af.fileUrl());
            a.setS3Object(af.s3Object());
            a.setType(af.type());
            a.setSortOrder(af.sortOrder() != null ? af.sortOrder() : order);
            attachmentRepository.save(a);
            order++;
        }

        log.info("Campaign saved: id={}, name={}", campaignId, dto.getName());
        return campaignId;
    }

    private void validateSchedule(CampaignFormDto dto) {
        if (dto.getScheduleType() == ScheduleType.ONE_TIME) {
            if (dto.getSendAt() == null) {
                throw new ValidationException("sendAt обязателен для ONE_TIME");
            }
            dto.setCronExpression(null);
        } else {
            if (dto.getCronExpression() == null || dto.getCronExpression().isBlank()) {
                throw new ValidationException("cronExpression обязателен для RECURRING");
            }
            try {
                CronExpression.parse(dto.getCronExpression());
            } catch (IllegalArgumentException e) {
                throw new ValidationException("Неверный cron: " + e.getMessage());
            }
        }
    }

    private void parseAttachmentsJson(CampaignFormDto dto) {
        if (dto.getAttachmentsJson() != null && !dto.getAttachmentsJson().isBlank()) {
            try {
                List<AttachmentFormDto> parsed = jsonMapper.readValue(
                        dto.getAttachmentsJson(), jsonMapper.getTypeFactory()
                                .constructCollectionType(List.class, AttachmentFormDto.class)
                         );
                dto.setAttachments(parsed);
            } catch (Exception e) {
                throw new ValidationException("Неверный формат вложений: " + e.getMessage());
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public CampaignDetailsDto findDetails(Long id) {
        Campaign c = campaignRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Campaign not found: " + id));

        CampaignMessage m = messageRepository.findByCampaignId(id).orElse(null);
        List<CampaignAttachment> attachments = m != null
                ? attachmentRepository.findByCampaignMessageIdOrderBySortOrderAsc(m.getId())
                : List.of();

        List<CampaignExecution> executions = executionRepository
                .findByCampaignIdOrderByScheduledAtDesc(id);

        Map<Long, Map<String, Long>> stats = new HashMap<>();
        for (CampaignExecution e : executions) {
            Map<String, Long> byStatus = outboxRepository
                    .findByCampaignExecutionId(e.getId()).stream()
                    .collect(Collectors.groupingBy(
                            om -> om.getStatus().name(),
                            Collectors.counting()));
            stats.put(e.getId(), byStatus);
        }

        return new CampaignDetailsDto(c, m, attachments, executions, stats);
    }

    @Override
    public void runNow(Long id) {
        Campaign c = campaignRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Campaign not found: " + id));

        if (c.getStatus() == CampaignStatus.CANCELLED || c.getStatus() == CampaignStatus.FINISHED) {
            throw new ValidationException("Нельзя запустить кампанию в статусе " + c.getStatus());
        }

        Instant scheduledAt = c.getScheduleType() == ScheduleType.ONE_TIME
                ? c.getSendAt()
                : Instant.now();

        c.setStatus(CampaignStatus.SCHEDULED);
        campaignRepository.save(c);

        log.info("Manual run of campaign {} with scheduledAt={}", id, scheduledAt);
        campaignService.execute(id, scheduledAt);
    }


    @Override
    @Transactional
    public void cancel(Long id) {
        Campaign c = campaignRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Campaign not found: " + id));

        if (c.getStatus() == CampaignStatus.FINISHED) {
            throw new ValidationException("Нельзя отменить завершённую кампанию");
        }
        c.setStatus(CampaignStatus.CANCELLED);
        c.setUpdatedAt(Instant.now());
        log.info("Campaign {} cancelled", id);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Campaign c = campaignRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Campaign not found: " + id));

        if (c.getStatus() != CampaignStatus.DRAFT && c.getStatus() != CampaignStatus.CANCELLED) {
            throw new ValidationException("Можно удалить только DRAFT или CANCELLED");
        }
        campaignRepository.delete(c);
        log.info("Campaign {} deleted", id);
    }

    private void parseAudienceParamsJson(CampaignFormDto dto) {
        String json = dto.getAudienceParamsJson();
        if (json == null || json.isBlank()) {
            dto.setAudienceParams(null);
            return;
        }
        try {
            AudienceParams params = jsonMapper.readValue(json, AudienceParams.class);
            dto.setAudienceParams(params);
        } catch (Exception e) {
            throw new ValidationException("Неверный формат audienceParams: " + e.getMessage());
        }
    }
}