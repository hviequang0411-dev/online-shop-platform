package spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.service;


import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.dto.request.ReportFormRequest;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.dto.response.ReportFormDefault;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.dto.response.ReportFormResponseForStaff;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.dto.response.ReportFormResponseForCustomer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.entity.ReportForm;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.entity.ReportResponse;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.enums.ReportStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.mapper.CustomerServiceMapper;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.repository.ReportFormRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.CustomerService.repository.ReportFormResponseRepo;
import spring.backend.m_bl5_g1_su25.OnlineShopping.ProductScreen.repository.ProductRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Customer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.Staff;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.CustomerRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.repository.StaffRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Service
@FieldDefaults(level = AccessLevel.PRIVATE)

public class CustomerService {

    ReportFormRepository reportRepo;
    StaffRepository staffRepo;
    CustomerRepository customerRepo;
    ProductRepository productRepo;
    CustomerServiceMapper customerServiceMapper;
    ReportFormResponseRepo reportFormResponseRepo;

    @Autowired
    public CustomerService(ReportFormRepository reportRepo,
                           StaffRepository staffRepo,
                           CustomerRepository customerRepo,
                           ProductRepository productRepo,
                           CustomerServiceMapper customerServiceMapper,
                           ReportFormResponseRepo reportFormResponseRepo) {
        this.reportRepo = reportRepo;
        this.staffRepo = staffRepo;
        this.customerRepo = customerRepo;
        this.productRepo = productRepo;
        this.customerServiceMapper = customerServiceMapper;
        this.reportFormResponseRepo = reportFormResponseRepo;
    }

    @Transactional
    public void createReportFromCustomer(ReportFormRequest request, String username) {
        Customer customer = customerRepo.findCustomerByUsername(username);
        if (customer == null) {
            throw new ResourceNotFoundException("Không tìm thấy thông tin khách hàng cho tài khoản: " + username);
        }
        createReportFromCustomer(request, customer);
    }



    @Transactional
    public void createReportFromCustomer(ReportFormRequest request, Customer customer) {
        ReportForm newReport = new ReportForm();
        newReport.setTitle(request.getTitle());
        newReport.setIssueType(request.getIssues());
        newReport.setDescription(request.getDescription());
        newReport.setCustomer(customer);
        newReport.setStatus(ReportStatus.IN_PROGRESS);
        newReport.setCreatedAt(LocalDateTime.now());

        MultipartFile imageFile = request.getImage();
        if (imageFile != null && !imageFile.isEmpty()) {

            String savedFileName = saveImageToFileSystem(imageFile);

            newReport.setImgUrl("/uploads/" + savedFileName);
        }

        Staff assignedStaff = findAvailableStaff();
        newReport.setStaff(assignedStaff);


        newReport.setStatus(ReportStatus.IN_PROGRESS);


            reportRepo.save(newReport);
    }

    private String saveImageToFileSystem(MultipartFile imageFile) {

        Path uploadDirectory = Paths.get("src/main/resources/static/uploads");


        String uniqueFileName = UUID.randomUUID().toString() + "_" + imageFile.getOriginalFilename();

        try {

            if (!Files.exists(uploadDirectory)) {
                Files.createDirectories(uploadDirectory);
            }


            Path filePath = uploadDirectory.resolve(uniqueFileName);


            Files.copy(imageFile.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

            return uniqueFileName;
        } catch (IOException e) {

            throw new RuntimeException("Failed to store image file.", e);
        }
    }

    private Staff findAvailableStaff() {
        List<Staff> availableStaff = staffRepo.findAll();
        if (availableStaff.isEmpty()) {
            return null;
        }

        int randomIndex = ThreadLocalRandom.current().nextInt(availableStaff.size());
        return availableStaff.get(randomIndex);
    }
    public List<ReportFormResponseForCustomer> findReportByCustomer(String customerName) {
        List<ReportForm> reportForms = reportRepo.findAllByUsername(customerName);

        return reportForms.stream().map(reportForm -> {
            Optional< ReportResponse> response =reportFormResponseRepo.findByReportFormId(reportForm.getReport_id());

            return ReportFormResponseForCustomer.builder()
                    .title(reportForm.getTitle())
                    .status(reportForm.getStatus())
                    .createdAt(reportForm.getCreatedAt())
                    .description(reportForm.getDescription())
                    .imgUrl(reportForm.getImgUrl())
                    .resolveAt(reportForm.getResolvedAt())
                    .staffResponse(response.map(ReportResponse::getResponse).orElse(null))
                    .build();
        }).collect(Collectors.toList());
    }
    public List<ReportFormResponseForStaff> findAllByReportId(Integer reportID) {
        return reportRepo.findAllReportFormsByReport_id(reportID)
                .stream()
                .map(customerServiceMapper::toReportForm)
                .collect(Collectors.toList());
    }

    public ReportForm findReportByReportId(Integer reportID) {
        return  reportRepo.findByReportId(reportID);
    }
    public List<ReportFormDefault> findAllReports(int page, int size) {
        if (size <= 0) {
            throw new IllegalArgumentException("Page size must be greater than zero.");
        }
        return reportRepo.findAllPaged(PageRequest.of(Math.max(0, page), size))
                .stream()
                .map(customerServiceMapper::toReportFormDefault)
                .collect(Collectors.toList());
    }
}
