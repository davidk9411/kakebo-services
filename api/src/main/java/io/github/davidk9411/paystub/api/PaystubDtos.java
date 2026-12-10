package io.github.davidk9411.paystub.api;

import io.github.davidk9411.paystub.common.domain.Paystub;
import io.github.davidk9411.paystub.common.domain.PaystubLineItem;
import io.github.davidk9411.paystub.common.domain.PaystubUpload;
import io.github.davidk9411.paystub.common.domain.Totals;
import io.github.davidk9411.paystub.common.domain.UploadStatus;
import io.github.davidk9411.paystub.parser.Category;
import io.github.davidk9411.paystub.parser.ItemCode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** JSON shapes returned by the API. Entities are never serialized directly. */
public final class PaystubDtos {

    private PaystubDtos() {
    }

    public record UploadAccepted(UUID id, UploadStatus status) {
    }

    public record Summary(UUID id, String filename, UploadStatus status, String error, Instant uploadedAt,
                          LocalDate payDate, BigDecimal grossPay, BigDecimal netPay) {

        static Summary of(PaystubUpload u, Paystub p) {
            return new Summary(u.getId(), u.getOriginalFilename(), u.getStatus(), u.getErrorMessage(), u.getCreatedAt(),
                    p == null ? null : p.getPayDate(),
                    p == null ? null : p.getCurrent().gross(),
                    p == null ? null : p.getCurrent().netPay());
        }
    }

    public record Detail(UUID id, String filename, UploadStatus status, String error, Instant uploadedAt,
                         Result result) {
    }

    public record Result(LocalDate payBeginDate, LocalDate payEndDate, LocalDate payDate,
                         Totals current, Totals ytd, boolean validationOk, String validationMessage,
                         List<Item> items) {

        static Result of(Paystub p) {
            return new Result(p.getPayBeginDate(), p.getPayEndDate(), p.getPayDate(), p.getCurrent(), p.getYtd(),
                    p.isValidationOk(), p.getValidationMessage(),
                    p.getItems().stream().map(Item::of).toList());
        }
    }

    public record Item(Category category, ItemCode code, String description, BigDecimal current, BigDecimal ytd) {
        static Item of(PaystubLineItem i) {
            return new Item(i.getCategory(), i.getCode(), i.getDescription(), i.getCurrentAmount(), i.getYtdAmount());
        }
    }
}
