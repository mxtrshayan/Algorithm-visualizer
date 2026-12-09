package studio.algo;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import studio.algo.model.Algorithm;
import studio.algo.report.PdfReportService;
import studio.algo.service.ExecutionService;

import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class PdfReportTest {
    private final ExecutionService executions = new ExecutionService();
    private final PdfReportService reports = new PdfReportService();

    @Test
    void createsReadableReportWithAuthoritativeSortMetrics() throws Exception {
        var execution = executions.execute(Algorithm.SELECTION, new int[]{4, 1, 3}, 0);
        byte[] pdf = reports.generate(Algorithm.SELECTION, PdfReportService.snapshot(Algorithm.SELECTION, execution));

        assertTrue(pdf.length > 1000);
        assertEquals("%PDF-", new String(pdf, 0, 5, java.nio.charset.StandardCharsets.US_ASCII));
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdf))) {
            assertEquals(1, document.getNumberOfPages());
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Algo Studio"));
            assertTrue(text.contains("Selection Sort"));
            assertTrue(text.contains("[4, 1, 3]"));
            assertTrue(text.contains("[1, 3, 4]"));
            assertMetric(text, "COMPARISONS", execution.metrics().comparisons());
            assertMetric(text, "SWAPS", execution.metrics().swaps());
            assertMetric(text, "WRITES", execution.metrics().writes());
            assertMetric(text, "ITERATIONS", execution.metrics().iterations());
            assertTrue(text.contains("N/A (non-recursive)"));
            assertTrue(text.contains("Best-case time") || text.contains("BEST-CASE TIME"));
            assertTrue(text.contains("Selection Sort always scans the remaining suffix:"));
            assertTrue(text.contains("Page 1 of 1"));
        }
    }

    @Test
    void includesSearchResultAndRecursiveCallCount() throws Exception {
        var search = executions.execute(Algorithm.BINARY, new int[]{1, 3, 5, 7}, 5);
        byte[] searchPdf = reports.generate(Algorithm.BINARY, PdfReportService.snapshot(Algorithm.BINARY, search));
        try (PDDocument document = PDDocument.load(searchPdf)) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Binary Search"));
            assertTrue(text.contains("Target 5 was found at index 2."));
            assertTrue(text.contains("[1, 3, 5, 7]"));
        }

        var recursive = executions.execute(Algorithm.MERGE, new int[]{4, 2, 1}, 0);
        try (PDDocument document = PDDocument.load(reports.generate(Algorithm.MERGE, PdfReportService.snapshot(Algorithm.MERGE, recursive)))) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Merge Sort"));
            assertTrue(text.contains("RECURSIVE CALLS"));
            assertMetric(text, "RECURSIVE CALLS", recursive.metrics().recursiveCalls());
        }
    }

    @Test
    void rejectsMissingExecutionData() {
        assertThrows(IllegalArgumentException.class, () -> reports.generate(Algorithm.BUBBLE, null));
        var execution = executions.execute(Algorithm.BUBBLE, new int[]{2, 1}, 0);
        assertThrows(IllegalArgumentException.class,
                () -> reports.generate(Algorithm.SELECTION, PdfReportService.snapshot(Algorithm.BUBBLE, execution)));
        assertThrows(IllegalArgumentException.class,
                () -> reports.generate(null, PdfReportService.snapshot(Algorithm.BUBBLE, execution)));
    }

    @ParameterizedTest
    @EnumSource(Algorithm.class)
    void generatesReportsForEveryCatalogAlgorithm(Algorithm algorithm) throws Exception {
        int[] input = algorithm == Algorithm.BINARY ? new int[]{1, 2, 3} : new int[]{3, 1, 2};
        int target = algorithm.search() ? 2 : 0;
        var execution = executions.execute(algorithm, input, target);

        try (PDDocument document = PDDocument.load(
                reports.generate(algorithm, PdfReportService.snapshot(algorithm, execution)))) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains(algorithm.name));
            assertTrue(text.contains("COMPARISONS"));
            assertTrue(text.contains("EXECUTION TIME"));
            assertTrue(text.contains(algorithm == Algorithm.MERGE || algorithm == Algorithm.QUICK || algorithm == Algorithm.HEAP
                    ? "RECURSIVE CALLS" : "N/A (non-recursive)"));
        }
    }

    @Test
    void includesFullMaximumSizeDatasets() throws Exception {
        int[] input = new int[80];
        for (int i = 0; i < input.length; i++) input[i] = 1000000 - i;
        var execution = executions.execute(Algorithm.MERGE, input, 0);

        try (PDDocument document = PDDocument.load(
                reports.generate(Algorithm.MERGE, PdfReportService.snapshot(Algorithm.MERGE, execution)))) {
            String text = new PDFTextStripper().getText(document).replaceAll("\\s+", " ");
            assertTrue(text.contains(Arrays.toString(input)));
            assertTrue(text.contains(Arrays.toString(execution.output())), text);
            assertTrue(text.contains("RECURSIVE CALLS"));
            assertTrue(text.contains("Page 1 of " + document.getNumberOfPages()));
        }
    }

    private void assertMetric(String text, String label, long value) {
        assertTrue(Pattern.compile(Pattern.quote(label) + "\\s+" + value).matcher(text).find(),
                () -> "Expected " + label + " to match execution metric " + value + " in: " + text);
    }
}
