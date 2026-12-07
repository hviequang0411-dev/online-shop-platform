package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.voucher.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.audit.service.AuditLogService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Voucher;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.VoucherType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.VoucherRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.web.PageParams;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class VoucherAdminService {

    private final VoucherRepository voucherRepository;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public Page<Voucher> search(String keyword, Boolean active, int page, int size) {
        String cleanKeyword = (keyword != null && !keyword.isBlank()) ? keyword.trim() : null;
        return voucherRepository.searchAdmin(cleanKeyword, active, PageParams.of(page, size));
    }

    @Transactional(readOnly = true)
    public Voucher getById(Integer voucherId) {
        return voucherRepository.findById(voucherId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy mã giảm giá"));
    }

    @Transactional
    public Voucher saveVoucher(Integer voucherId,
                               String code,
                               VoucherType type,
                               BigDecimal value,
                               BigDecimal maxDiscount,
                               BigDecimal minOrderAmount,
                               Integer usageLimit,
                               Integer perUserLimit,
                               LocalDateTime startsAt,
                               LocalDateTime expiresAt,
                               Boolean active) {
        String normalizedCode = code != null ? code.trim().toUpperCase(Locale.ROOT) : "";
        if (normalizedCode.isEmpty() || normalizedCode.length() > 50) {
            throw new BusinessException("Mã voucher phải từ 1 đến 50 ký tự");
        }
        if (type == null) {
            throw new BusinessException("Vui lòng chọn loại voucher");
        }
        if (value == null || value.signum() <= 0) {
            throw new BusinessException("Giá trị voucher phải lớn hơn 0");
        }
        if (type == VoucherType.PERCENT && value.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new BusinessException("Voucher phần trăm không được vượt quá 100%");
        }
        if (minOrderAmount != null && minOrderAmount.signum() < 0) {
            throw new BusinessException("Đơn tối thiểu không được âm");
        }
        if (usageLimit != null && usageLimit < 1) {
            throw new BusinessException("Giới hạn lượt dùng phải lớn hơn 0");
        }
        int effectivePerUserLimit = perUserLimit != null ? perUserLimit : 1;
        if (effectivePerUserLimit < 1) {
            throw new BusinessException("Giới hạn mỗi người dùng phải lớn hơn 0");
        }
        if (startsAt != null && expiresAt != null && expiresAt.isBefore(startsAt)) {
            throw new BusinessException("Thời gian kết thúc phải sau thời gian bắt đầu");
        }

        Voucher existingByCode = voucherRepository.findByCodeIgnoreCase(normalizedCode).orElse(null);
        if (existingByCode != null && !existingByCode.getVoucherId().equals(voucherId)) {
            throw new BusinessException("Mã voucher \"" + normalizedCode + "\" đã tồn tại");
        }

        boolean isCreate = voucherId == null;
        Voucher voucher = isCreate ? new Voucher() : getById(voucherId);
        voucher.setCode(normalizedCode);
        voucher.setType(type);
        voucher.setValue(value);
        voucher.setMaxDiscount(maxDiscount);
        voucher.setMinOrderAmount(minOrderAmount != null ? minOrderAmount : BigDecimal.ZERO);
        voucher.setUsageLimit(usageLimit);
        voucher.setPerUserLimit(effectivePerUserLimit);
        voucher.setStartsAt(startsAt);
        voucher.setExpiresAt(expiresAt);
        voucher.setActive(active != null ? active : true);

        Voucher saved = voucherRepository.save(voucher);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("code", saved.getCode());
        detail.put("type", saved.getType().name());
        detail.put("value", saved.getValue());
        detail.put("active", saved.getActive());
        auditLogService.record(isCreate ? "VOUCHER_CREATE" : "VOUCHER_UPDATE", "VOUCHER", saved.getVoucherId(), detail);
        return saved;
    }

    @Transactional
    public Voucher toggleActive(Integer voucherId) {
        Voucher voucher = getById(voucherId);
        voucher.setActive(!Boolean.TRUE.equals(voucher.getActive()));
        Voucher saved = voucherRepository.save(voucher);
        auditLogService.record("VOUCHER_TOGGLE", "VOUCHER", saved.getVoucherId(),
                Map.of("code", saved.getCode(), "active", saved.getActive()));
        return saved;
    }
}
