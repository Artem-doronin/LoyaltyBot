package com.example.LoyaltyBot.service.campaign;

import com.example.LoyaltyBot.dto.campaign.CampaignDetailsDto;
import com.example.LoyaltyBot.dto.campaign.CampaignFormDto;
import com.example.LoyaltyBot.dto.campaign.CampaignListItemDto;

import java.util.List;

public interface CampaignAdminService {

    List<CampaignListItemDto> findAllForList();

    CampaignFormDto newForm();

    CampaignFormDto findForm(Long id);

    Long save(CampaignFormDto dto);

    CampaignDetailsDto findDetails(Long id);

    void runNow(Long id);

    void cancel(Long id);

    void delete(Long id);
}