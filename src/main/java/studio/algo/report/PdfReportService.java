package studio.algo.report;

import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JREmptyDataSource;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperReport;
import studio.algo.model.Algorithm;
import studio.algo.service.ExecutionService;
import studio.algo.trace.Trace;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class PdfReportService {
    private static final String TEMPLATE = "/reports/execution-report.jrxml";
    private static final DateTimeFormatter GENERATED_AT = DateTimeFormatter.ofPattern("d MMM uuuu, HH:mm", Locale.ROOT);
    private static volatile JasperReport compiledReport;

    public record ReportData(String algorithmId, int[] input, int[] output, int target, int foundIndex,
                             double executionMicros, Trace.Metrics metrics, String bestComplexity,
                             String averageComplexity, String worstComplexity, String spaceComplexity,
                             String caseLabel, String observedComplexity, String analysisExplanation) {
        public ReportData {
            input = input == null ? null : input.clone();
            output = output == null ? null : output.clone();
        }
        @Override public int[] input() { return input == null ? null : input.clone(); }
        @Override public int[] output() { return output == null ? null : output.clone(); }
    }

    public static ReportData snapshot(Algorithm algorithm, ExecutionService.Execution execution) {
        var analysis = execution.analysis();
        return new ReportData(algorithm.id, execution.input(), execution.output(), execution.target(),
                execution.foundIndex(), execution.executionMicros(), execution.metrics(), analysis.best(),
                analysis.average(), analysis.worst(), analysis.space(), analysis.caseLabel(),
                analysis.observed(), analysis.explanation());
    }

    public byte[] generate(Algorithm algorithm, ReportData execution) throws IOException, JRException {
        if (algorithm == null || execution == null) {
            throw new IllegalArgumentException("An algorithm execution is required to generate a report.");
        }
        if (!algorithm.id.equals(execution.algorithmId()) || execution.input() == null || execution.output() == null
                || execution.input().length != execution.output().length || execution.metrics() == null
                || execution.bestComplexity() == null || execution.averageComplexity() == null
                || execution.worstComplexity() == null || execution.spaceComplexity() == null
                || execution.caseLabel() == null || execution.observedComplexity() == null
                || execution.analysisExplanation() == null) {
            throw new IllegalArgumentException("The execution is missing report data. Run the algorithm again.");
        }

        Map<String, Object> parameters = new HashMap<>();
        parameters.put("generatedAt", LocalDateTime.now().format(GENERATED_AT));
        parameters.put("algorithmName", algorithm.name);
        parameters.put("algorithmDescription", pdfText(algorithm.description));
        parameters.put("inputDataset", Arrays.toString(execution.input()));
        parameters.put("outputDataset", Arrays.toString(execution.output()));
        parameters.put("searchResult", algorithm.search()
                ? "Target " + execution.target() + (execution.foundIndex() < 0
                    ? " was not found." : " was found at index " + execution.foundIndex() + ".")
                : "");
        parameters.put("comparisons", Long.toString(execution.metrics().comparisons()));
        parameters.put("swaps", Long.toString(execution.metrics().swaps()));
        parameters.put("writes", Long.toString(execution.metrics().writes()));
        parameters.put("iterations", Long.toString(execution.metrics().iterations()));
        parameters.put("recursiveCalls", isRecursive(algorithm)
                ? Long.toString(execution.metrics().recursiveCalls()) : "N/A (non-recursive)");
        parameters.put("executionTime", String.format(Locale.ROOT, "%.2f microseconds", execution.executionMicros()));
        parameters.put("bestComplexity", pdfText(execution.bestComplexity()));
        parameters.put("averageComplexity", pdfText(execution.averageComplexity()));
        parameters.put("worstComplexity", pdfText(execution.worstComplexity()));
        parameters.put("spaceComplexity", pdfText(execution.spaceComplexity()));
        parameters.put("caseLabel", pdfText(execution.caseLabel()));
        parameters.put("observedComplexity", pdfText(execution.observedComplexity()));
        parameters.put("analysisExplanation", pdfText(execution.analysisExplanation()));

        var print = JasperFillManager.fillReport(report(), parameters, new JREmptyDataSource(1));
        return JasperExportManager.exportReportToPdf(print);
    }

    private static boolean isRecursive(Algorithm algorithm) {
        return algorithm == Algorithm.MERGE || algorithm == Algorithm.QUICK || algorithm == Algorithm.HEAP;
    }

    private static String pdfText(String value) {
        return value.replace("²", "^2").replace("³", "^3").replace("¹", "^1")
                .replace("Θ", "Theta").replace("µ", "micro").replace("−", "-")
                .replace("–", "-").replace("—", "-").replace("≤", "<=")
                .replace("≥", ">=").replace("→", "->").replace("×", "x")
                .replace("≠", "!=").replace("·", " | ").replace("…", "...");
    }

    private static JasperReport report() throws IOException, JRException {
        JasperReport current = compiledReport;
        if (current != null) return current;
        synchronized (PdfReportService.class) {
            if (compiledReport == null) {
                try (InputStream template = PdfReportService.class.getResourceAsStream(TEMPLATE)) {
                    if (template == null) throw new IOException("The PDF report template is missing.");
                    compiledReport = JasperCompileManager.compileReport(template);
                }
            }
            return compiledReport;
        }
    }
}
