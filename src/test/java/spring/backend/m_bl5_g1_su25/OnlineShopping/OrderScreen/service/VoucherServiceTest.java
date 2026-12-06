package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.entity.Voucher;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.VoucherType;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.VoucherRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.VoucherUsageRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VoucherServiceTest {

    @Mock
    private VoucherRepository voucherRepository;

    @Mock
    private VoucherUsageRepository voucherUsageRepository;

    private VoucherService voucherService;

    @BeforeEach
    void setUp() {
        voucherService = new VoucherService(voucherRepository, voucherUsageRepository);
    }

    @Test
    void percentVoucherCapsAtMaxDiscount() {
        Voucher voucher = Voucher.builder()
                .voucherId(1)
                .code("AURA10")
                .type(VoucherType.PERCENT)
                .value(new BigDecimal("10.00"))
                .maxDiscount(new BigDecimal("50000.00"))
                .minOrderAmount(new BigDecimal("200000.00"))
                .perUserLimit(1)
                .active(true)
                .build();
        when(voucherRepository.findByCodeIgnoreCase("AURA10")).thenReturn(Optional.of(voucher));
        when(voucherUsageRepository.countActiveByVoucherAndUser(1, 10)).thenReturn(0L);

        VoucherService.VoucherApplication result = voucherService.preview(
                "aura10", 10, new BigDecimal("800000.00"), new BigDecimal("25000.00"));

        assertEquals(new BigDecimal("50000.00"), result.productDiscount());
        assertEquals(new BigDecimal("25000.00"), result.effectiveShippingFee());
        assertEquals("AURA10", result.code());
    }

    @Test
    void fixedAndFreeShippingVouchersApplyCorrectly() {
        Voucher fixed = Voucher.builder()
                .voucherId(2)
                .code("FIX50K")
                .type(VoucherType.FIXED)
                .value(new BigDecimal("50000.00"))
                .minOrderAmount(new BigDecimal("100000.00"))
                .perUserLimit(2)
                .active(true)
                .build();
        when(voucherRepository.findByCodeIgnoreCase("FIX50K")).thenReturn(Optional.of(fixed));
        VoucherService.VoucherApplication fixedApp = voucherService.preview(
                "FIX50K", null, new BigDecimal("200000.00"), new BigDecimal("35000.00"));
        assertEquals(new BigDecimal("50000.00"), fixedApp.productDiscount());
        assertEquals(new BigDecimal("35000.00"), fixedApp.effectiveShippingFee());

        Voucher freeShip = Voucher.builder()
                .voucherId(3)
                .code("FREESHIP")
                .type(VoucherType.FREE_SHIPPING)
                .value(BigDecimal.ZERO)
                .maxDiscount(new BigDecimal("30000.00"))
                .minOrderAmount(new BigDecimal("100000.00"))
                .perUserLimit(1)
                .active(true)
                .build();
        when(voucherRepository.findByCodeIgnoreCase("FREESHIP")).thenReturn(Optional.of(freeShip));
        VoucherService.VoucherApplication shipApp = voucherService.preview(
                "FREESHIP", null, new BigDecimal("200000.00"), new BigDecimal("35000.00"));
        assertEquals(new BigDecimal("0.00"), shipApp.productDiscount());
        assertEquals(new BigDecimal("5000.00"), shipApp.effectiveShippingFee());
    }

    @Test
    void expiredOrBelowMinOrderThrowsBusinessException() {
        Voucher expired = Voucher.builder()
                .voucherId(4)
                .code("OLD")
                .type(VoucherType.FIXED)
                .value(new BigDecimal("20000.00"))
                .expiresAt(LocalDateTime.now().minusDays(1))
                .active(true)
                .build();
        when(voucherRepository.findByCodeIgnoreCase("OLD")).thenReturn(Optional.of(expired));
        assertThrows(BusinessException.class,
                () -> voucherService.preview("OLD", null, new BigDecimal("300000.00"), BigDecimal.ZERO));

        Voucher minOrder = Voucher.builder()
                .voucherId(5)
                .code("MIN300")
                .type(VoucherType.FIXED)
                .value(new BigDecimal("30000.00"))
                .minOrderAmount(new BigDecimal("300000.00"))
                .active(true)
                .build();
        when(voucherRepository.findByCodeIgnoreCase("MIN300")).thenReturn(Optional.of(minOrder));
        assertThrows(BusinessException.class,
                () -> voucherService.preview("MIN300", null, new BigDecimal("200000.00"), BigDecimal.ZERO));
    }
}
