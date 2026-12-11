package studio.algo;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import studio.algo.model.Algorithm;
import studio.algo.report.PdfReportService;
import studio.algo.service.ExecutionJob;
import studio.algo.service.ExecutionService;
import studio.algo.trace.Trace;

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
            assertEquals(2, document.getNumberOfPages());
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Algo Studio"));
            assertTrue(text.contains("Selection Sort"));
            assertTrue(text.contains("EXECUTION STATUS: Completed"));
            assertTrue(text.contains("[4, 1, 3]"));
            assertTrue(text.contains("[1, 3, 4]"));
            assertMetric(text, "COMPARISONS", execution.metrics().comparisons());
            assertMetric(text, "SWAPS", execution.metrics().swaps());
            assertMetric(text, "WRITES", execution.metrics().writes());
            assertMetric(text, "ITERATIONS", execution.metrics().iterations());
            assertTrue(text.contains("N/A (non-recursive)"));
            assertTrue(text.contains("Best-case time") || text.contains("BEST-CASE TIME"));
            assertTrue(text.contains("Selection Sort always scans the remaining suffix:"));
            assertTrue(text.contains("Page 1 of 2"));
            assertTrue(text.contains("Execution graph"));
            assertTrue(text.contains("Tree visualization is not applicable"));
            assertEquals(1,imageCount(document));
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
            assertTrue(text.contains("Trace-derived tree through step"));
            assertTrue(text.contains("cumulative comparisons, swaps, and writes"));
            assertTrue(imageCount(document)>=2);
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

    @Test
    void partialAndFailureReportsAreStatusSpecificAndNeverClaimSuccessfulOutput() throws Exception {
            int[] input={5,4,3,2,1};
            ExecutionJob stopped=new ExecutionJob(Algorithm.BUBBLE,input,0);
            assertThrows(Trace.ExecutionStoppedException.class,()->executions.executeTraced(
                    Algorithm.BUBBLE,input,0,stopped::stopRequested,event->{
                        stopped.append(event);
                        if(event.metrics().comparisons()==3)stopped.requestStop();
                    }));
            stopped.stop();
            var partial=stopped.snapshot(0);
            int step=Math.min(3,partial.events().size()-1);
            byte[] partialPdf=reports.generateStatusReport(Algorithm.BUBBLE,partial,"partial",step);
            try(PDDocument document=PDDocument.load(new ByteArrayInputStream(partialPdf))) {
                String text=new PDFTextStripper().getText(document);
                assertTrue(text.contains("PARTIAL EXECUTION REPORT"));
                assertTrue(text.contains("EXECUTION STATUS: Stopped by User"));
                assertTrue(text.contains("CURRENT PLAYBACK ARRAY - INCOMPLETE"));
                assertTrue(text.contains(Arrays.toString(partial.events().get(step).array())));
                assertFalse(text.contains(Arrays.toString(new int[]{1,2,3,4,5})));
                assertTrue(text.contains("Execution was stopped by the user before completion."));
                assertMetric(text,"COMPARISONS",partial.events().get(step).metrics().comparisons());
            }
            assertThrows(IllegalArgumentException.class,()->reports.generateStatusReport(Algorithm.BUBBLE,partial,"completed",step));
            assertThrows(IllegalArgumentException.class,()->reports.generateStatusReport(Algorithm.BUBBLE,partial,"partial",0));

            ExecutionJob failed=new ExecutionJob(Algorithm.QUICK,input,0);
            failed.append(new Trace.Event("ready",0,"Ready.",input,new int[0],new boolean[input.length],
                    new boolean[input.length],0,input.length-1,-1,input.length,-1,0,
                    new Trace.Metrics(0,0,0,0,0),0));
            failed.append(new Trace.Event("compare",5,"Compared pivot values.",input,new int[]{0,3},
                    new boolean[input.length],new boolean[input.length],0,input.length-1,0,input.length,-1,0,
                    new Trace.Metrics(1,0,0,0,1),10));
            failed.fail(new IllegalStateException("simulated partition failure"));
            var failure=failed.snapshot(0);
            byte[] failurePdf=reports.generateStatusReport(Algorithm.QUICK,failure,"failure",1);
            try(PDDocument document=PDDocument.load(new ByteArrayInputStream(failurePdf))) {
                String text=new PDFTextStripper().getText(document);
                assertTrue(text.contains("FAILURE REPORT"));
                assertTrue(text.contains("EXECUTION STATUS: Failed"));
                assertTrue(text.contains("LAST DISPLAYED ARRAY STATE - NOT A SUCCESSFUL OUTPUT"));
                assertTrue(text.contains("simulated partition failure"));
                assertMetric(text,"COMPARISONS",1);
            }
        assertThrows(IllegalArgumentException.class,()->reports.generateStatusReport(Algorithm.QUICK,failure,"partial",1));
    }

    @Test
    void progressReportUsesOnlyMetricsAndArrayThroughDisplayedStep() throws Exception {
        int[] input={4,2,1};
        var execution=executions.executeTraced(Algorithm.MERGE,input,0,()->false,event->{});
        ExecutionJob running=new ExecutionJob(Algorithm.MERGE,input,0);
        execution.events().forEach(running::append);
        var snapshot=running.snapshot(0);
        try(PDDocument document=PDDocument.load(new ByteArrayInputStream(
                reports.generateStatusReport(Algorithm.MERGE,snapshot,"progress",0)))) {
            String text=new PDFTextStripper().getText(document);
            assertTrue(text.contains("PARTIAL PLAYBACK REPORT"));
            assertTrue(text.contains("CURRENT PLAYBACK ARRAY"));
            assertTrue(text.contains(Arrays.toString(input)));
            assertMetric(text,"COMPARISONS",0);
        }
        int step=Math.min(3,snapshot.events().size()-2);
        Trace.Event displayed=snapshot.events().get(step);
        try(PDDocument document=PDDocument.load(new ByteArrayInputStream(
                reports.generateStatusReport(Algorithm.MERGE,snapshot,"progress",step)))) {
            String text=new PDFTextStripper().getText(document);
            assertTrue(text.contains("PARTIAL PLAYBACK REPORT"));
            assertTrue(text.contains("EXECUTION STATUS: Playback in progress"));
            assertTrue(text.contains("CURRENT PLAYBACK ARRAY"));
            assertTrue(text.contains(Arrays.toString(displayed.array())));
            assertMetric(text,"COMPARISONS",displayed.metrics().comparisons());
            assertTrue(text.contains("Trace-derived tree through step"));
            assertTrue(imageCount(document)>=2);
        }
        assertThrows(IllegalArgumentException.class,()->reports.generateStatusReport(
                Algorithm.MERGE,snapshot,"completed",step));
    }

    private int imageCount(PDDocument document) throws Exception {
        int count=0;
        for(var page:document.getPages()) {
            var resources=page.getResources();
            for(var name:resources.getXObjectNames())
                if(resources.getXObject(name) instanceof PDImageXObject)count++;
        }
        return count;
    }

    private void assertMetric(String text, String label, long value) {
        assertTrue(Pattern.compile(Pattern.quote(label) + "\\s+" + value).matcher(text).find(),
                () -> "Expected " + label + " to match execution metric " + value + " in: " + text);
    }
}
