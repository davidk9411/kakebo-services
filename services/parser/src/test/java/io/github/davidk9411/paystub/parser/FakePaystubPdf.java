package io.github.davidk9411.paystub.parser;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Builds a synthetic NYS OSC style paystub. All names and numbers are made up.
 * Expected totals: gross 3,725.25, taxes 987.88, deductions 474.79, net 2,262.58.
 */
public final class FakePaystubPdf {

    private final PDPageContentStream out;
    private final PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final float pageHeight;

    private FakePaystubPdf(PDPageContentStream out, float pageHeight) {
        this.out = out;
        this.pageHeight = pageHeight;
    }

    public static byte[] build() throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.LETTER);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                new FakePaystubPdf(cs, page.getMediaBox().getHeight()).draw();
            }
            doc.save(bytes);
            return bytes.toByteArray();
        }
    }

    private void draw() throws IOException {
        text(40, 40, "New York State Office of the State Comptroller");
        text(40, 55, "Name: JANE Q SAMPLE");
        text(300, 55, "Employee ID: 00000000");
        text(40, 70, "Pay Begin Date: 11/13/2026");
        text(220, 70, "Pay End Date: 11/26/2026");
        text(400, 70, "Check Date: 12/10/2026");

        text(40, 100, "HOURS AND EARNINGS");
        text(40, 115, "Description");
        right(230, 115, "Rate");
        right(290, 115, "Hours");
        right(380, 115, "Current");
        right(480, 115, "YTD");
        earning(130, "Regular Pay", "45.1234", "80.00", "3,609.87", "79,417.14");
        earning(145, "Location Pay", null, null, "115.38", "2,538.36");
        earning(160, "Retro Pay", null, null, null, "500.00");

        text(40, 190, "TAXES");
        text(300, 190, "BEFORE-TAX DEDUCTIONS");
        text(40, 205, "Description");
        right(200, 205, "Current");
        right(270, 205, "YTD");
        text(300, 205, "Description");
        right(480, 205, "Current");
        right(560, 205, "YTD");
        left(220, "Fed Withholdng", "412.33", "9,071.26");
        left(235, "Fed OASDI/EE", "230.97", "5,112.24");
        left(250, "Fed MED/EE", "54.02", "1,195.60");
        left(265, "NY Withholdng", "180.11", "3,962.42");
        left(280, "NY NYC Withholdng", "110.45", "2,429.90");
        rightItem(220, "NYSHIP Health", "85.40", "1,878.80");
        rightItem(235, "NYS Deferred Comp 457", "200.00", "4,400.00");
        rightItem(250, "ERS Tier 6 414H", "144.39", "3,176.58");

        text(40, 310, "EMPLOYER PAID BENEFITS");
        text(300, 310, "AFTER-TAX DEDUCTIONS");
        text(40, 325, "Description");
        right(200, 325, "Current");
        right(270, 325, "YTD");
        text(300, 325, "Description");
        right(480, 325, "Current");
        right(560, 325, "YTD");
        left(340, "NYSHIP Employer", "900.00", "19,800.00");
        rightItem(340, "CSEA Union Dues", "45.00", "990.00");
        rightItem(355, "Total:", "45.00", "990.00");

        text(70, 390, "TOTAL GROSS");
        text(160, 390, "FED TAXABLE GROSS");
        text(280, 390, "TOTAL TAXES");
        text(370, 390, "TOTAL DEDUCTIONS");
        text(490, 390, "NET PAY");
        summary(405, "Current", "3,725.25", "3,295.46", "987.88", "474.79", "2,262.58");
        summary(420, "YTD", "82,455.50", "72,500.12", "21,771.42", "10,445.38", "50,238.70");

        text(40, 460, "Deposit account ****0000");
    }

    private void earning(float y, String desc, String rate, String hours, String current, String ytd) throws IOException {
        text(40, y, desc);
        if (rate != null) right(230, y, rate);
        if (hours != null) right(290, y, hours);
        if (current != null) right(380, y, current);
        if (ytd != null) right(480, y, ytd);
    }

    private void left(float y, String desc, String current, String ytd) throws IOException {
        text(40, y, desc);
        right(200, y, current);
        right(270, y, ytd);
    }

    private void rightItem(float y, String desc, String current, String ytd) throws IOException {
        text(300, y, desc);
        right(480, y, current);
        right(560, y, ytd);
    }

    private void summary(float y, String label, String... values) throws IOException {
        text(20, y, label);
        float[] centers = {102, 214, 312, 420, 513};
        for (int i = 0; i < values.length; i++) {
            float w = width(values[i]);
            text(centers[i] - w / 2, y, values[i]);
        }
    }

    private void right(float xRight, float y, String s) throws IOException {
        text(xRight - width(s), y, s);
    }

    private float width(String s) throws IOException {
        return font.getStringWidth(s) / 1000f * 9f;
    }

    private void text(float x, float yFromTop, String s) throws IOException {
        out.beginText();
        out.setFont(font, 9f);
        out.newLineAtOffset(x, pageHeight - yFromTop);
        out.showText(s);
        out.endText();
    }
}
