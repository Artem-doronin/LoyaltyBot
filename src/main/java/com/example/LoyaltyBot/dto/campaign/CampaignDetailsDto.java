package com.example.LoyaltyBot.dto.campaign;

import com.example.LoyaltyBot.entity.campaigns.Campaign;
import com.example.LoyaltyBot.entity.campaigns.CampaignAttachment;
import com.example.LoyaltyBot.entity.campaigns.CampaignExecution;
import com.example.LoyaltyBot.entity.campaigns.CampaignMessage;

import java.util.List;
import java.util.Map;

public record CampaignDetailsDto(
        Campaign campaign,
        CampaignMessage message,
        List<CampaignAttachment> attachments,
        List<CampaignExecution> executions,
        Map<Long, Map<String, Long>> outboxStatsByExecution
) {}