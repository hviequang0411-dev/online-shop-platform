package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Order;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Voucher;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.VoucherUsage;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.VoucherType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.VoucherRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.VoucherUsageRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.UserScreen.entity.User;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class VoucherService {

    public record VoucherApplication(
            Voucher voucher,
            String code,
            BigDecimal productDiscount,
            BigDecimal effectiveShippingFee) {}

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final VoucherRepository voucherRepository;
    private final VoucherUsageRepository voucherUsageRepository;

    @Transactional(readOnly = true)
    public VoucherApplication preview(String rawCode, Integer userId, BigDecimal subtotal, BigDecimal rawShippingFee) {
        BigDecimal normalizedShip = nonNegative(rawShippingFee);
        if (rawCode == null || rawCode.isBlank()) {
            return new VoucherApplication(null, null, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), normalizedShip);
        }
        String code = rawCode.trim().toUpperCase();
        Voucher voucher = voucherRepository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new BusinessException("Mã giảm giá \"" + code + "\" không tồn tại"));

        LocalDateTime now = LocalDateTime.now();
        validateEligibility(voucher, userId, subtotal, now, true);
        return computeApplication(voucher, nonNegative(subtotal), normalizedShip);
    }

    @Transactional
    public VoucherApplication claimForCheckout(String rawCode, Integer userId, BigDecimal subtotal, BigDecimal rawShippingFee) {
        BigDecimal normalizedShip = nonNegative(rawShippingFee);
        if (rawCode == null || rawCode.isBlank()) {
            return new VoucherApplication(null, null, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), normalizedShip);
        }
        String code = rawCode.trim().toUpperCase();
        Voucher voucher = voucherRepository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new BusinessException("Mã giảm giá \"" + code + "\" không tồn tại"));

        LocalDateTime now = LocalDateTime.now();
        validateEligibility(voucher, userId, subtotal, now, false);

        int claimed = voucherRepository.claimUsage(voucher.getVoucherId(), now);
        if (claimed == 0) {
            throw new BusinessException("Mã giảm giá \"" + voucher.getCode() + "\" đã hết lượt sử dụng hoặc hết hạn");
        }
        // OrderServiceImpl.checkout already locks the customer's user row, so one customer's checkouts run one at a
        // time. This check does not rely on that: claimUsage holds the voucher row lock until the checkout commits,
        // and the locking re-count sees usages committed by concurrent checkouts, which the snapshot read in
        // validateEligibility can miss. Throwing here rolls back the whole checkout, including the claim above.
        if (userId != null && voucher.getPerUserLimit() != null && voucher.getPerUserLimit() > 0) {
            long userCount = voucherUsageRepository.countActiveByVoucherAndUserLocking(voucher.getVoucherId(), userId);
            if (userCount >= voucher.getPerUserLimit()) {
                throw new BusinessException("Bạn đã sử dụng hết lượt cho mã giảm giá \"" + voucher.getCode() + "\"");
            }
        }
        return computeApplication(voucher, nonNegative(subtotal), normalizedShip);
    }

    @Transactional
    public void recordUsage(Voucher voucher, User user, Order order) {
        if (voucher == null || user == null || order == null) {
            return;
        }
        voucherUsageRepository.save(VoucherUsage.builder()
                .voucher(voucher)
                .user(user)
                .order(order)
                .build());
    }

    @Transactional
    public void releaseForOrder(Integer orderId) {
        if (orderId == null) {
            return;
        }
        voucherUsageRepository.findActiveByOrderId(orderId).ifPresent(usage -> {
            int updated = voucherUsageRepository.markReleased(usage.getVoucherUsageId(), LocalDateTime.now());
            if (updated == 1 && usage.getVoucher() != null) {
                voucherRepository.decrementUsage(usage.getVoucher().getVoucherId());
            }
        });
    }

    private void validateEligibility(Voucher voucher, Integer userId, BigDecimal subtotal,
                                     LocalDateTime now, boolean checkGlobalUsageInMemory) {
        if (!Boolean.TRUE.equals(voucher.getActive())) {
            throw new BusinessException("Mã giảm giá \"" + voucher.getCode() + "\" đã ngừng áp dụng");
        }
        if (voucher.getStartsAt() != null && now.isBefore(voucher.getStartsAt())) {
            throw new BusinessException("Mã giảm giá \"" + voucher.getCode() + "\" chưa đến thời gian sử dụng");
        }
        if (voucher.getExpiresAt() != null && now.isAfter(voucher.getExpiresAt())) {
            throw new BusinessException("Mã giảm giá \"" + voucher.getCode() + "\" đã hết hạn");
        }
        if (checkGlobalUsageInMemory && voucher.getUsageLimit() != null
                && voucher.getUsedCount() != null
                && voucher.getUsedCount() >= voucher.getUsageLimit()) {
            throw new BusinessException("Mã giảm giá \"" + voucher.getCode() + "\" đã hết lượt sử dụng");
        }
        BigDecimal safeSubtotal = nonNegative(subtotal);
        BigDecimal minOrder = nonNegative(voucher.getMinOrderAmount());
        if (safeSubtotal.compareTo(minOrder) < 0) {
            throw new BusinessException("Đơn hàng cần tối thiểu " + minOrder.toPlainString() + "₫ để dùng mã này");
        }
        if (userId != null && voucher.getPerUserLimit() != null && voucher.getPerUserLimit() > 0) {
            long userCount = voucherUsageRepository.countActiveByVoucherAndUser(voucher.getVoucherId(), userId);
            if (userCount >= voucher.getPerUserLimit()) {
                throw new BusinessException("Bạn đã sử dụng hết lượt cho mã giảm giá \"" + voucher.getCode() + "\"");
            }
        }
    }

    private VoucherApplication computeApplication(Voucher voucher, BigDecimal subtotal, BigDecimal shippingFee) {
        BigDecimal productDiscount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal effectiveShipping = shippingFee;

        if (voucher.getType() == VoucherType.PERCENT) {
            BigDecimal pct = nonNegative(voucher.getValue());
            BigDecimal raw = subtotal.multiply(pct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            if (voucher.getMaxDiscount() != null && voucher.getMaxDiscount().signum() > 0) {
                raw = raw.min(voucher.getMaxDiscount().setScale(2, RoundingMode.HALF_UP));
            }
            productDiscount = raw.min(subtotal);
        } else if (voucher.getType() == VoucherType.FIXED) {
            BigDecimal raw = nonNegative(voucher.getValue());
            if (voucher.getMaxDiscount() != null && voucher.getMaxDiscount().signum() > 0) {
                raw = raw.min(voucher.getMaxDiscount().setScale(2, RoundingMode.HALF_UP));
            }
            productDiscount = raw.min(subtotal);
        } else if (voucher.getType() == VoucherType.FREE_SHIPPING) {
            BigDecimal reduction = (voucher.getMaxDiscount() != null && voucher.getMaxDiscount().signum() > 0)
                    ? shippingFee.min(voucher.getMaxDiscount().setScale(2, RoundingMode.HALF_UP))
                    : shippingFee;
            effectiveShipping = shippingFee.subtract(reduction).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        }

        return new VoucherApplication(voucher, voucher.getCode(), productDiscount, effectiveShipping);
    }

    private static BigDecimal nonNegative(BigDecimal value) {
        if (value == null || value.signum() < 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
