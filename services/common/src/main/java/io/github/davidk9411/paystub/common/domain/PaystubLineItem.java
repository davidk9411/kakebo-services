package io.github.davidk9411.paystub.common.domain;

import io.github.davidk9411.paystub.parser.Category;
import io.github.davidk9411.paystub.parser.ItemCode;
import io.github.davidk9411.paystub.parser.LineItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "paystub_line_item")
public class PaystubLineItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "paystub_id", nullable = false)
    private Paystub paystub;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ItemCode code;

    @Column(nullable = false)
    private String description;

    @Column(name = "current_amount", nullable = false)
    private BigDecimal currentAmount;

    @Column(name = "ytd_amount", nullable = false)
    private BigDecimal ytdAmount;

    protected PaystubLineItem() {
    }

    PaystubLineItem(Paystub paystub, int sortOrder, LineItem item) {
        this.paystub = paystub;
        this.sortOrder = sortOrder;
        this.category = item.category();
        this.code = item.code();
        this.description = item.description();
        this.currentAmount = item.current();
        this.ytdAmount = item.ytd();
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public Category getCategory() {
        return category;
    }

    public ItemCode getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getCurrentAmount() {
        return currentAmount;
    }

    public BigDecimal getYtdAmount() {
        return ytdAmount;
    }
}
