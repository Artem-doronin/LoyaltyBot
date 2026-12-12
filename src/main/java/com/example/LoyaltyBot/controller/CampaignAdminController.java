package com.example.LoyaltyBot.controller;

import com.example.LoyaltyBot.dto.campaign.CampaignFormDto;
import com.example.LoyaltyBot.service.campaign.CampaignAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@Slf4j
@RequestMapping("/admin/campaigns")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class CampaignAdminController {

    private final CampaignAdminService adminService;

    @GetMapping
    public String list(Model model) {
        model.addAttribute("campaigns", adminService.findAllForList());
        return "campaigns/list";
    }

    @GetMapping("/create")
    public String createForm(Model model) {
        model.addAttribute("campaign", adminService.newForm());
        return "campaigns/form";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("campaign", adminService.findForm(id));
        return "campaigns/form";
    }

    @PostMapping("/save")
    public String save(@Valid @ModelAttribute("campaign") CampaignFormDto dto,
                       BindingResult result,
                       RedirectAttributes ra) {

        if (result.hasErrors()) {
            result.getAllErrors().forEach(e -> log.warn("Validation error: {}", e));
            return "campaigns/form";
        }

        if (result.hasErrors()) {
            return "campaigns/form";
        }
        try {
            Long id = adminService.save(dto);
            ra.addFlashAttribute("successMessage", "Кампания сохранена");
            return "redirect:/admin/campaigns/" + id;
        } catch (Exception e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/campaigns/create";
        }
    }

    @GetMapping("/{id}")
    public String details(@PathVariable Long id, Model model) {
        model.addAttribute("campaign", adminService.findDetails(id));
        return "campaigns/details";
    }

    @PostMapping("/{id}/run")
    public String runNow(@PathVariable Long id, RedirectAttributes ra) {
        try {
            adminService.runNow(id);
            ra.addFlashAttribute("successMessage", "Кампания запущена");
        } catch (Exception e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/campaigns/" + id;
    }

    @PostMapping("/{id}/cancel")
    public String cancel(@PathVariable Long id, RedirectAttributes ra) {
        try {
            adminService.cancel(id);
            ra.addFlashAttribute("successMessage", "Кампания отменена");
        } catch (Exception e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/campaigns/" + id;
    }

    @GetMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try {
            adminService.delete(id);
            ra.addFlashAttribute("successMessage", "Кампания удалена");
        } catch (Exception e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/campaigns";
    }
}