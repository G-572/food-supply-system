package com.foodsupply.module.settlement.service;

import com.foodsupply.common.BizException;
import com.foodsupply.module.settlement.mapper.SettlementMapper;
import com.foodsupply.module.settlement.vo.ProductSettlementVO;
import com.foodsupply.module.settlement.vo.SettlementVO;
import com.foodsupply.module.settlement.vo.SupplierSettlementVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * 月结统计。口径只有一条：已收货，且收货时间落在所选月份。
 * 用收货时间而不是创建时间，是因为钱实际是按收货结算的。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SettlementService {

    private final SettlementMapper settlementMapper;

    public SettlementVO monthly(String month, Long supplierId,
                                Long currentSupplierId, boolean admin) {
        YearMonth target = parseMonth(month);
        // 左闭右开，避免 12-01 00:00:00 的单被算进两个月
        LocalDateTime start = target.atDay(1).atStartOfDay();
        LocalDateTime end = start.plusMonths(1);

        SettlementVO vo = summarize(start, end, resolveScope(supplierId, currentSupplierId, admin));
        vo.setMonth(target.toString());
        log.debug("月结统计: month={}, 单数={}, 金额={}", vo.getMonth(), vo.getOrderCount(), vo.getTotalAmount());
        return vo;
    }

    /**
     * 按天结算。口径和按月一致，只是区间缩成 [当天 00:00, 次日 00:00)。
     * 不传日期就按今天。
     */
    public SettlementVO daily(String date, Long supplierId,
                              Long currentSupplierId, boolean admin) {
        LocalDate target = parseDate(date);
        LocalDateTime start = target.atStartOfDay();
        LocalDateTime end = start.plusDays(1);

        SettlementVO vo = summarize(start, end, resolveScope(supplierId, currentSupplierId, admin));
        vo.setDate(target.toString());
        log.debug("按日结算: date={}, 单数={}, 金额={}", vo.getDate(), vo.getOrderCount(), vo.getTotalAmount());
        return vo;
    }

    /** 两种粒度共用的汇总逻辑，区间由调用方给定 */
    private SettlementVO summarize(LocalDateTime start, LocalDateTime end, Long scope) {
        List<SupplierSettlementVO> bySupplier = settlementMapper.summarizeBySupplier(start, end, scope);
        List<ProductSettlementVO> byProduct = settlementMapper.summarizeByProduct(start, end, scope);

        SettlementVO vo = new SettlementVO();
        vo.setBySupplier(bySupplier);
        vo.setByProduct(byProduct);
        vo.setDaily(settlementMapper.summarizeByDay(start, end, scope));
        vo.setByCategory(settlementMapper.summarizeByCategory(start, end, scope));
        vo.setOrderCount(bySupplier.stream()
                .mapToInt(item -> item.getOrderCount() == null ? 0 : item.getOrderCount())
                .sum());
        vo.setTotalAmount(bySupplier.stream()
                .map(SupplierSettlementVO::getTotalAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        return vo;
    }

    /**
     * 供货商账号直接按死成自己绑定的那家，传别人的 id 也会被忽略。
     * 管理员可以指定看某一家；采购员看全部（部门整体支出）。
     */
    private Long resolveScope(Long supplierId, Long currentSupplierId, boolean admin) {
        if (currentSupplierId != null) {
            return currentSupplierId;
        }
        return admin ? supplierId : null;
    }

    /** 不传就按今天，传了必须是 yyyy-MM-dd */
    private LocalDate parseDate(String date) {
        if (!StringUtils.hasText(date)) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(date.trim());
        } catch (DateTimeParseException e) {
            throw BizException.badRequest("日期格式应为 yyyy-MM-dd，例如 2026-12-14");
        }
    }

    /** 不传就按当月，传了必须是 yyyy-MM */
    private YearMonth parseMonth(String month) {
        if (!StringUtils.hasText(month)) {
            return YearMonth.now();
        }
        try {
            return YearMonth.parse(month.trim());
        } catch (DateTimeParseException e) {
            throw BizException.badRequest("月份格式应为 yyyy-MM，例如 2026-11");
        }
    }
}
