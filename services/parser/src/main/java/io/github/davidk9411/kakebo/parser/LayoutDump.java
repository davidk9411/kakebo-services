package io.github.davidk9411.kakebo.parser;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

import java.io.File;
import java.util.Locale;

/**
 * Local debugging tool: prints every line with word x positions so you can see how your stub
 * is laid out and tune {@link NysOscKakeboParser}. Runs entirely offline.
 *
 * <pre>
 * ./mvnw -q -pl services/parser compile exec:java -Dexec.mainClass=io.github.davidk9411.kakebo.parser.LayoutDump -Dexec.args="/path/to/stub.pdf"
 * </pre>
 *
 * The output contains your personal data. Do not paste it anywhere public.
 */
public final class LayoutDump {
    private LayoutDump() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            System.err.println("usage: LayoutDump <paystub.pdf>");
            System.exit(2);
        }
        try (PDDocument doc = Loader.loadPDF(new File(args[0]))) {
            for (PositionedText.Line line : PositionedText.extract(doc)) {
                StringBuilder sb = new StringBuilder(String.format(Locale.ROOT, "p%d y=%6.1f |", line.page(), line.y()));
                for (PositionedText.Word w : line.words()) {
                    sb.append(String.format(Locale.ROOT, " %s@%.0f-%.0f", w.text(), w.x(), w.xEnd()));
                }
                System.out.println(sb);
            }
        }
    }
}
