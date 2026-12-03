package spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.controller;

import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.CustomUserDetails;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.dto.request.ReportFormRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.dto.response.ReportFormDefault;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.dto.response.ReportFormResponseForCustomer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.entity.ReportForm;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.enums.IssueType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.service.CustomerService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.service.ResponseService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.service.ProductService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.enums.Role;

import java.util.List;

@Controller
@RequestMapping("/customerService")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CustomerServiceController {
    CustomerService reportService;
    ProductService productService;
    ResponseService responseService;

    @Autowired
    public CustomerServiceController(ResponseService responseService,
                                     ProductService productService,
                                     CustomerService reportService) {
        this.responseService = responseService;
        this.productService = productService;
        this.reportService = reportService;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/reportHistoryForCustomer")
    public String showFormHistory(Model model,
                                  @AuthenticationPrincipal CustomUserDetails currentUser,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "10") int size) {
        String userName = currentUser.getUsername();
        List<ReportFormResponseForCustomer> reportForm = reportService.findReportByCustomer(userName);

        model.addAttribute("reportForm", reportForm);
        model.addAttribute("page", page);
        model.addAttribute("size", size);
        return "/customerService/reportHistoryForCustomer";
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/reportForm")
    public String showNewReportForm(Model model) {
        model.addAttribute("ReportFormRequest", new ReportFormRequest());
        model.addAttribute("issueTypes", IssueType.values());

        return "/customerService/reportForm";
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/reportForm")
    public String handleSubmitReport(@Valid @ModelAttribute("ReportFormRequest") ReportFormRequest ReportFormRequest,
                                     BindingResult bindingResult,
                                     @RequestParam(value = "image", required = false) MultipartFile image,
                                     @AuthenticationPrincipal CustomUserDetails currentUser,
                                     RedirectAttributes redirectAttributes,
                                     Model model) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("products", productService.findAll());
            model.addAttribute("issues", IssueType.values());
            model.addAttribute("issueTypes", IssueType.values());
            return "/customerService/reportForm";
        }

        if (currentUser == null || currentUser.getRole() != Role.CUSTOMER) {
            return "redirect:/authority/signin";
        }
        if (image != null && !image.isEmpty() && ReportFormRequest.getImage() == null) {
            ReportFormRequest.setImage(image);
        }
        reportService.createReportFromCustomer(ReportFormRequest, currentUser.getUsername());

        redirectAttributes.addFlashAttribute("successMessage", "Your report has been submitted successfully!");
        return "redirect:/guest";
    }

    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    @GetMapping("/reportViewForStaff")
    public String showReportReviewPage(Model model,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "10") int size) {
        if (page < 0) {
            page = 0;
        }
        if (size <= 0) {
            size = 10;
        }
        List<ReportFormDefault> allReports = reportService.findAllReports(page, size);

        model.addAttribute("allReports", allReports);
        model.addAttribute("currentPage", page);
        model.addAttribute("pageSize", size);
        model.addAttribute("hasNextPage", allReports.size() == size);
        return "/customerService/reportViewForStaff";
    }

    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    @GetMapping("/{reportId}/respondFormForStaff")
    public String showRespondPage(@PathVariable Integer reportId, Model model) {
        ReportForm respondreport = reportService.findReportByReportId(reportId);
        model.addAttribute("respondreport", respondreport);
        return "/customerService/respondFormForStaff";
    }

    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    @PostMapping("/{reportId}/respond")
    public String submitResponse(@PathVariable Integer reportId,
                                 @RequestParam("responseText") String responseText,
                                 @AuthenticationPrincipal CustomUserDetails currentUser,
                                 RedirectAttributes redirectAttributes) {
        responseService.createStaffResponse(reportId, responseText, currentUser.getUserId());

        redirectAttributes.addFlashAttribute("successMessage", "Response sent successfully!");
        return "redirect:/customerService/reportViewForStaff";
    }
}
