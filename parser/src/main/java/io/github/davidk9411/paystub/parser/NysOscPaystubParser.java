package io.github.davidk9411.paystub.parser;

import io.github.davidk9411.paystub.parser.PositionedText.Line;
import io.github.davidk9411.paystub.parser.PositionedText.Word;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rule-based parser for New York State Office of the State Comptroller (OSC) paystubs.
 *
 * <p>The layout assumptions (PeopleSoft-style "advice of deposit"):
 * <ul>
 *   <li>Section headers such as {@code HOURS AND EARNINGS}, {@code TAXES},
 *       {@code BEFORE-TAX DEDUCTIONS}, {@code AFTER-TAX DEDUCTIONS}, {@code EMPLOYER PAID BENEFITS}.
 *       Several headers can share one line; each then owns a column.</li>
 *   <li>Each section may have a sub-header line with {@code Current} and {@code YTD} labels.
 *       Amounts are matched to the nearest label by their right edge.</li>
 *   <li>A summary table with {@code TOTAL GROSS ... NET PAY} headers, followed by rows
 *       starting with {@code Current} and {@code YTD}.</li>
 * </ul>
 * If a real stub differs, run {@link LayoutDump} on it locally and adjust the header lists below.
 *
 * <p>Privacy: everything above the first section header (name, address, employee id) is skipped,
 * and nothing is logged.
 */
public class NysOscPaystubParser {

    /** Longest phrases first so "BEFORE-TAX DEDUCTIONS" wins over "DEDUCTIONS". */
    private static final Map<String, Category> SECTION_HEADERS = new LinkedHashMap<>();

    static {
        SECTION_HEADERS.put("EMPLOYER PAID BENEFITS", Category.EMPLOYER_BENEFIT);
        SECTION_HEADERS.put("BEFORE-TAX DEDUCTIONS", Category.PRE_TAX_DEDUCTION);
        SECTION_HEADERS.put("BEFORE TAX DEDUCTIONS", Category.PRE_TAX_DEDUCTION);
        SECTION_HEADERS.put("PRE-TAX DEDUCTIONS", Category.PRE_TAX_DEDUCTION);
        SECTION_HEADERS.put("AFTER-TAX DEDUCTIONS", Category.POST_TAX_DEDUCTION);
        SECTION_HEADERS.put("AFTER TAX DEDUCTIONS", Category.POST_TAX_DEDUCTION);
        SECTION_HEADERS.put("POST-TAX DEDUCTIONS", Category.POST_TAX_DEDUCTION);
        SECTION_HEADERS.put("HOURS AND EARNINGS", Category.EARNING);
        SECTION_HEADERS.put("EARNINGS", Category.EARNING);
        SECTION_HEADERS.put("TAXES", Category.TAX);
    }

    private static final List<String> SUMMARY_HEADERS = List.of(
            "FED TAXABLE GROSS", "TOTAL GROSS", "TOTAL TAXES", "TOTAL DEDUCTIONS", "NET PAY");

    private static final Pattern DATE = Pattern.compile("(\\d{1,2}/\\d{1,2}/\\d{2,4})");
    private static final Pattern BEGIN_DATE = Pattern.compile("(?i)(?:pay|period)\\s+(?:begin|start)(?:\\s+date)?:?\\s*" + DATE.pattern());
    private static final Pattern END_DATE = Pattern.compile("(?i)(?:pay|period)\\s+end(?:\\s+date)?:?\\s*" + DATE.pattern());
    private static final Pattern PAY_DATE = Pattern.compile("(?i)(?:check|advice|pay|payment)\\s+date:?\\s*" + DATE.pattern());

    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");

    public ParsedPaystub parse(byte[] pdf) throws PaystubParseException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            if (document.isEncrypted()) {
                throw new PaystubParseException("PDF is encrypted");
            }
            List<Line> lines = PositionedText.extract(document);
            if (lines.isEmpty()) {
                throw new PaystubParseException("No text found. Scanned (image-only) PDFs are not supported yet");
            }
            return parse(lines);
        } catch (IOException e) {
            throw new PaystubParseException("Could not read PDF", e);
        }
    }

    ParsedPaystub parse(List<Line> lines) throws PaystubParseException {
        List<LineItem> items = new ArrayList<>();
        Map<String, BigDecimal> summaryCurrent = new LinkedHashMap<>();
        Map<String, BigDecimal> summaryYtd = new LinkedHashMap<>();

        List<Column> columns = List.of();
        List<HeaderCell> summaryHeader = null;

        for (Line line : lines) {
            List<HeaderCell> summary = findPhrases(line, SUMMARY_HEADERS);
            if (summary.size() >= 2 && summary.stream().anyMatch(h -> h.label().equals("NET PAY"))) {
                summaryHeader = summary;
                columns = List.of();
                continue;
            }
            List<HeaderCell> sections = findPhrases(line, SECTION_HEADERS.keySet());
            if (!sections.isEmpty() && looksLikeHeaderLine(line, sections)) {
                columns = toColumns(line, sections);
                summaryHeader = null;
                continue;
            }
            if (summaryHeader != null) {
                readSummaryRow(line, summaryHeader, summaryCurrent, summaryYtd);
                continue;
            }
            for (Column column : columns) {
                Line segment = line.slice(column.fromX(), column.toX());
                if (segment.isEmpty()) {
                    continue;
                }
                if (isSubHeader(segment)) {
                    column.subHeader = segment.words();
                    continue;
                }
                parseItem(column, segment).ifPresent(items::add);
            }
        }

        if (items.isEmpty() && summaryCurrent.isEmpty()) {
            throw new PaystubParseException("No paystub sections recognized. Is this an NYS OSC paystub?");
        }

        String fullText = String.join("\n", lines.stream().map(Line::text).toList());
        ParsedPaystub.Totals current = totals(summaryCurrent, items, true);
        ParsedPaystub.Totals ytd = totals(summaryYtd, items, false);
        return new ParsedPaystub(
                findDate(BEGIN_DATE, fullText),
                findDate(END_DATE, fullText),
                findDate(PAY_DATE, fullText),
                current,
                ytd,
                List.copyOf(items),
                validate(current, items));
    }

    // ---- sections ---------------------------------------------------------------------------

    private static final class Column {
        final Category category;
        final float fromX;
        final float toX;
        List<Word> subHeader = List.of();

        Column(Category category, float fromX, float toX) {
            this.category = category;
            this.fromX = fromX;
            this.toX = toX;
        }

        float fromX() {
            return fromX;
        }

        float toX() {
            return toX;
        }
    }

    private record HeaderCell(String label, float x, float xEnd) {
        float center() {
            return (x + xEnd) / 2f;
        }
    }

    /** A header line is mostly header words, not an item that happens to contain "TAXES". */
    private static boolean looksLikeHeaderLine(Line line, List<HeaderCell> cells) {
        long headerWords = cells.stream().mapToLong(c -> c.label().split(" ").length).sum();
        boolean hasMoney = line.words().stream().anyMatch(w -> Amounts.isMoney(w.text()));
        return !hasMoney && headerWords * 2 >= line.words().size();
    }

    private static List<Column> toColumns(Line line, List<HeaderCell> cells) {
        List<HeaderCell> sorted = new ArrayList<>(cells);
        sorted.sort(Comparator.comparingDouble(HeaderCell::x));
        List<Column> columns = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            // A column starts a little left of its header so left-padded descriptions are kept.
            float from = i == 0 ? Float.NEGATIVE_INFINITY : sorted.get(i).x() - 2f;
            float to = i + 1 < sorted.size() ? sorted.get(i + 1).x() - 2f : Float.POSITIVE_INFINITY;
            columns.add(new Column(SECTION_HEADERS.get(sorted.get(i).label()), from, to));
        }
        return columns;
    }

    private static boolean isSubHeader(Line segment) {
        return segment.words().stream().anyMatch(w -> w.upper().equals("YTD") || w.upper().equals("CURRENT"))
                && segment.words().stream().noneMatch(w -> Amounts.isMoney(w.text()));
    }

    private static Optional<LineItem> parseItem(Column column, Line segment) {
        List<Word> words = segment.words();
        int firstNumber = -1;
        for (int i = 0; i < words.size(); i++) {
            if (Amounts.isNumber(words.get(i).text())) {
                firstNumber = i;
                break;
            }
        }
        if (firstNumber <= 0) {
            return Optional.empty(); // no description or no amounts
        }
        String description = String.join(" ", words.subList(0, firstNumber).stream().map(Word::text).toList()).trim();
        if (description.toUpperCase(Locale.ROOT).startsWith("TOTAL")) {
            return Optional.empty();
        }
        List<Word> money = words.subList(firstNumber, words.size()).stream()
                .filter(w -> Amounts.isMoney(w.text())).toList();
        if (money.isEmpty()) {
            return Optional.empty();
        }

        BigDecimal current = BigDecimal.ZERO;
        BigDecimal ytd = BigDecimal.ZERO;
        Optional<Word> ytdLabel = label(column.subHeader, "YTD");
        Optional<Word> currentLabel = label(column.subHeader, "CURRENT");
        for (Word amount : money) { // left to right, so the rightmost amount in a block wins (skips hours/rate)
            BigDecimal value = Amounts.parse(amount.text()).orElse(BigDecimal.ZERO);
            boolean isYtd;
            if (ytdLabel.isPresent() && currentLabel.isPresent()) {
                isYtd = distance(ytdLabel.get(), amount) < distance(currentLabel.get(), amount);
            } else if (ytdLabel.isPresent()) {
                Word nearest = column.subHeader.stream()
                        .min(Comparator.comparingDouble(l -> distance(l, amount))).orElseThrow();
                isYtd = nearest == ytdLabel.get();
            } else {
                // No sub-header: last amount is YTD, the one before it is current.
                isYtd = amount == money.getLast();
                if (!isYtd && amount != money.get(money.size() - 2)) {
                    continue;
                }
            }
            if (isYtd) {
                ytd = value;
            } else {
                current = value;
            }
        }
        if (ytdLabel.isEmpty() && money.size() == 1) {
            // A lone amount without column labels is ambiguous; treat it as this period's amount.
            current = ytd;
            ytd = BigDecimal.ZERO;
        }
        return Optional.of(new LineItem(column.category, ItemCode.classify(column.category, description),
                description, current, ytd));
    }

    private static Optional<Word> label(List<Word> labels, String name) {
        return labels.stream().filter(w -> w.upper().equals(name)).findFirst();
    }

    /** Amounts are right-aligned, so compare right edges; centered labels also work reasonably. */
    private static double distance(Word label, Word amount) {
        return Math.min(Math.abs(label.xEnd() - amount.xEnd()), Math.abs(label.center() - amount.center()));
    }

    // ---- summary -----------------------------------------------------------------------------

    private static void readSummaryRow(Line line, List<HeaderCell> header,
                                       Map<String, BigDecimal> current, Map<String, BigDecimal> ytd) {
        if (line.isEmpty()) {
            return;
        }
        String first = line.words().getFirst().upper();
        Map<String, BigDecimal> target = first.startsWith("CURRENT") ? current : first.startsWith("YTD") ? ytd : null;
        if (target == null) {
            return;
        }
        for (Word w : line.words()) {
            if (!Amounts.isMoney(w.text())) {
                continue;
            }
            HeaderCell cell = header.stream()
                    .min(Comparator.comparingDouble(h -> Math.abs(h.center() - w.center())))
                    .orElseThrow();
            Amounts.parse(w.text()).ifPresent(v -> target.put(cell.label(), v));
        }
    }

    private static ParsedPaystub.Totals totals(Map<String, BigDecimal> printed, List<LineItem> items, boolean current) {
        Map<Category, BigDecimal> sums = new EnumMap<>(Category.class);
        for (LineItem i : items) {
            sums.merge(i.category(), current ? i.current() : i.ytd(), BigDecimal::add);
        }
        BigDecimal gross = printed.getOrDefault("TOTAL GROSS", sums.getOrDefault(Category.EARNING, BigDecimal.ZERO));
        BigDecimal taxes = printed.getOrDefault("TOTAL TAXES", sums.getOrDefault(Category.TAX, BigDecimal.ZERO));
        BigDecimal deductions = printed.getOrDefault("TOTAL DEDUCTIONS",
                sums.getOrDefault(Category.PRE_TAX_DEDUCTION, BigDecimal.ZERO)
                        .add(sums.getOrDefault(Category.POST_TAX_DEDUCTION, BigDecimal.ZERO)));
        return new ParsedPaystub.Totals(gross, printed.get("FED TAXABLE GROSS"), taxes, deductions, printed.get("NET PAY"));
    }

    private static ParsedPaystub.Validation validate(ParsedPaystub.Totals t, List<LineItem> items) {
        List<String> problems = new ArrayList<>();
        if (t.netPay() == null) {
            problems.add("Net pay not found on the stub");
        } else {
            BigDecimal expected = t.grossPay().subtract(t.totalTaxes()).subtract(t.totalDeductions());
            if (expected.subtract(t.netPay()).abs().compareTo(TOLERANCE) > 0) {
                problems.add("Gross - taxes - deductions = " + expected + " but net pay is " + t.netPay());
            }
        }
        BigDecimal earningSum = items.stream().filter(i -> i.category() == Category.EARNING)
                .map(LineItem::current).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (earningSum.signum() != 0 && earningSum.subtract(t.grossPay()).abs().compareTo(TOLERANCE) > 0) {
            problems.add("Earnings items add up to " + earningSum + " but total gross is " + t.grossPay());
        }
        return problems.isEmpty()
                ? new ParsedPaystub.Validation(true, "Gross - taxes - deductions matches net pay")
                : new ParsedPaystub.Validation(false, String.join("; ", problems));
    }

    // ---- helpers -----------------------------------------------------------------------------

    /** Finds each phrase in the line (token by token, case-insensitive). Each word is used once. */
    private static List<HeaderCell> findPhrases(Line line, Iterable<String> phrases) {
        List<Word> words = line.words();
        boolean[] used = new boolean[words.size()];
        List<HeaderCell> found = new ArrayList<>();
        for (String phrase : phrases) {
            String[] tokens = phrase.split(" ");
            for (int i = 0; i + tokens.length <= words.size(); i++) {
                boolean match = true;
                for (int t = 0; t < tokens.length && match; t++) {
                    match = !used[i + t] && words.get(i + t).upper().equals(tokens[t]);
                }
                if (match) {
                    for (int t = 0; t < tokens.length; t++) {
                        used[i + t] = true;
                    }
                    found.add(new HeaderCell(phrase, words.get(i).x(), words.get(i + tokens.length - 1).xEnd()));
                }
            }
        }
        return found;
    }

    private static LocalDate findDate(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        if (!m.find()) {
            return null;
        }
        String raw = m.group(1);
        for (String format : List.of("M/d/yyyy", "M/d/yy")) {
            try {
                return LocalDate.parse(raw, DateTimeFormatter.ofPattern(format));
            } catch (DateTimeParseException ignored) {
                // try next
            }
        }
        return null;
    }
}
