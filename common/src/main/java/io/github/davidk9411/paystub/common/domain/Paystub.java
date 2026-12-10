package io.github.davidk9411.paystub.common.domain;

import io.github.davidk9411.paystub.parser.LineItem;
import io.github.davidk9411.paystub.parser.ParsedPaystub;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "paystub")
public class Paystub {

    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "upload_id", nullable = false, unique = true)
    private PaystubUpload upload;

    @Column(name = "pay_begin_date")
    private LocalDate payBeginDate;

    @Column(name = "pay_end_date")
    private LocalDate payEndDate;

    @Column(name = "pay_date")
    private LocalDate payDate;

    @Embedded
    @AttributeOverride(name = "gross", column = @Column(name = "gross_current"))
    @AttributeOverride(name = "fedTaxableGross", column = @Column(name = "fed_taxable_gross_current"))
    @AttributeOverride(name = "totalTaxes", column = @Column(name = "total_taxes_current"))
    @AttributeOverride(name = "totalDeductions", column = @Column(name = "total_deductions_current"))
    @AttributeOverride(name = "netPay", column = @Column(name = "net_pay_current"))
    private Totals current;

    @Embedded
    @AttributeOverride(name = "gross", column = @Column(name = "gross_ytd"))
    @AttributeOverride(name = "fedTaxableGross", column = @Column(name = "fed_taxable_gross_ytd"))
    @AttributeOverride(name = "totalTaxes", column = @Column(name = "total_taxes_ytd"))
    @AttributeOverride(name = "totalDeductions", column = @Column(name = "total_deductions_ytd"))
    @AttributeOverride(name = "netPay", column = @Column(name = "net_pay_ytd"))
    private Totals ytd;

    @Column(name = "validation_ok", nullable = false)
    private boolean validationOk;

    @Column(name = "validation_message")
    private String validationMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "paystub", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<PaystubLineItem> items = new ArrayList<>();

    protected Paystub() {
    }

    public static Paystub from(PaystubUpload upload, ParsedPaystub parsed) {
        Paystub p = new Paystub();
        p.id = UUID.randomUUID();
        p.upload = upload;
        p.payBeginDate = parsed.payBeginDate();
        p.payEndDate = parsed.payEndDate();
        p.payDate = parsed.payDate();
        p.current = Totals.from(parsed.current());
        p.ytd = Totals.from(parsed.ytd());
        p.validationOk = parsed.validation().ok();
        p.validationMessage = parsed.validation().message();
        int order = 0;
        for (LineItem item : parsed.items()) {
            p.items.add(new PaystubLineItem(p, order++, item));
        }
        return p;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public PaystubUpload getUpload() {
        return upload;
    }

    public LocalDate getPayBeginDate() {
        return payBeginDate;
    }

    public LocalDate getPayEndDate() {
        return payEndDate;
    }

    public LocalDate getPayDate() {
        return payDate;
    }

    public Totals getCurrent() {
        return current;
    }

    public Totals getYtd() {
        return ytd;
    }

    public boolean isValidationOk() {
        return validationOk;
    }

    public String getValidationMessage() {
        return validationMessage;
    }

    public List<PaystubLineItem> getItems() {
        return items;
    }
}
