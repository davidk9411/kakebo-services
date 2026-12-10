package io.github.davidk9411.paystub.parser;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Extracts words with their x/y coordinates so that side-by-side sections
 * (e.g. TAXES on the left and DEDUCTIONS on the right) can be split into columns.
 */
public final class PositionedText {

    /** A word on a page. x and xEnd are in PDF points from the left edge. */
    public record Word(String text, float x, float xEnd, float y, int page) {
        public String upper() {
            return text.toUpperCase(Locale.ROOT);
        }

        public float center() {
            return (x + xEnd) / 2f;
        }
    }

    /** Words that share a baseline, sorted left to right. */
    public record Line(int page, float y, List<Word> words) {
        public String text() {
            return String.join(" ", words.stream().map(Word::text).toList());
        }

        public Line slice(float fromX, float toX) {
            return new Line(page, y, words.stream().filter(w -> w.x() >= fromX && w.x() < toX).toList());
        }

        public boolean isEmpty() {
            return words.isEmpty();
        }
    }

    private static final float SAME_LINE_TOLERANCE = 2.5f;

    private PositionedText() {
    }

    public static List<Line> extract(PDDocument document) throws IOException {
        List<Word> words = new ArrayList<>();
        PDFTextStripper stripper = new PDFTextStripper() {
            @Override
            protected void writeString(String text, List<TextPosition> positions) {
                // PDFBox calls this once per line with a list of glyphs; split on spaces ourselves
                // so that every word keeps its own coordinates.
                StringBuilder current = new StringBuilder();
                TextPosition first = null;
                TextPosition last = null;
                for (TextPosition p : positions) {
                    String u = p.getUnicode();
                    boolean gap = last != null && p.getXDirAdj() - (last.getXDirAdj() + last.getWidthDirAdj()) > p.getWidthOfSpace() * 0.8f;
                    if (u == null || u.isBlank() || gap) {
                        flush(current, first, last);
                        current.setLength(0);
                        first = null;
                        last = null;
                        if (u == null || u.isBlank()) {
                            continue;
                        }
                    }
                    if (first == null) {
                        first = p;
                    }
                    current.append(u);
                    last = p;
                }
                flush(current, first, last);
            }

            private void flush(StringBuilder sb, TextPosition first, TextPosition last) {
                if (sb.isEmpty() || first == null) {
                    return;
                }
                words.add(new Word(sb.toString(), first.getXDirAdj(),
                        last.getXDirAdj() + last.getWidthDirAdj(), first.getYDirAdj(), getCurrentPageNo()));
            }
        };
        stripper.setSortByPosition(true);
        stripper.getText(document);
        return group(words);
    }

    static List<Line> group(List<Word> words) {
        List<Word> sorted = new ArrayList<>(words);
        sorted.sort(Comparator.comparingInt(Word::page).thenComparingDouble(Word::y).thenComparingDouble(Word::x));
        List<Line> lines = new ArrayList<>();
        List<Word> bucket = new ArrayList<>();
        for (Word w : sorted) {
            if (!bucket.isEmpty()) {
                Word head = bucket.getFirst();
                if (head.page() != w.page() || Math.abs(head.y() - w.y()) > SAME_LINE_TOLERANCE) {
                    lines.add(toLine(bucket));
                    bucket = new ArrayList<>();
                }
            }
            bucket.add(w);
        }
        if (!bucket.isEmpty()) {
            lines.add(toLine(bucket));
        }
        return lines;
    }

    private static Line toLine(List<Word> bucket) {
        List<Word> ws = new ArrayList<>(bucket);
        ws.sort(Comparator.comparingDouble(Word::x));
        return new Line(ws.getFirst().page(), ws.getFirst().y(), List.copyOf(ws));
    }
}
