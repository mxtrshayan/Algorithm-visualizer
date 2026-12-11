package studio.algo.report;

import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JREmptyDataSource;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperReport;
import studio.algo.model.Algorithm;
import studio.algo.service.ExecutionService;
import studio.algo.service.ExecutionJob;
import studio.algo.trace.Trace;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class PdfReportService {
    private static final String TEMPLATE = "/reports/execution-report.jrxml";
    private static final DateTimeFormatter GENERATED_AT = DateTimeFormatter.ofPattern("d MMM uuuu, HH:mm", Locale.ROOT);
    private static volatile JasperReport compiledReport;

    public record ReportData(String algorithmId, String status, String reportTitle, String stateLabel,
                             int[] input, int[] output, int[] currentArray, int target, int foundIndex,
                             double executionMicros, Trace.Metrics metrics, String bestComplexity,
                             String averageComplexity, String worstComplexity, String spaceComplexity,
                             String caseLabel, String observedComplexity, String analysisExplanation,
                             String lastOperation, String errorDetails, List<Trace.Event> events, int playbackStep) {
        public ReportData {
            input = input == null ? null : input.clone();
            output = output == null ? null : output.clone();
            currentArray = currentArray == null ? null : currentArray.clone();
            events = events == null ? List.of() : List.copyOf(events);
        }
        @Override public int[] input() { return input == null ? null : input.clone(); }
        @Override public int[] output() { return output == null ? null : output.clone(); }
        @Override public int[] currentArray() { return currentArray == null ? null : currentArray.clone(); }
    }

    public static ReportData snapshot(Algorithm algorithm, ExecutionService.Execution execution) {
        var analysis = execution.analysis();
        return new ReportData(algorithm.id, "Completed", "ALGORITHM EXECUTION REPORT", "OUTPUT",
                execution.input(), execution.output(), execution.output(), execution.target(),
                execution.foundIndex(), execution.events().getLast().elapsedMicros(), execution.metrics(), analysis.best(),
                analysis.average(), analysis.worst(), analysis.space(), analysis.caseLabel(),
                analysis.observed(), analysis.explanation(), "Algorithm execution completed.", null,
                execution.events(), execution.events().size()-1);
    }

    public byte[] generate(Algorithm algorithm, ReportData execution) throws IOException, JRException {
        if (algorithm == null || execution == null) {
            throw new IllegalArgumentException("An algorithm execution is required to generate a report.");
        }
        if (!algorithm.id.equals(execution.algorithmId()) || execution.input() == null || execution.output() == null
                || ! "Completed".equals(execution.status()) || execution.input().length != execution.output().length || execution.metrics() == null
                || execution.bestComplexity() == null || execution.averageComplexity() == null
                || execution.worstComplexity() == null || execution.spaceComplexity() == null
                || execution.caseLabel() == null || execution.observedComplexity() == null
                || execution.analysisExplanation() == null || execution.events().isEmpty()
                || execution.playbackStep()!=execution.events().size()-1
                || !"complete".equals(execution.events().getLast().type())) {
            throw new IllegalArgumentException("A completed execution is required for the normal report.");
        }
        return render(algorithm,execution);
    }

    public byte[] generateStatusReport(Algorithm algorithm,ExecutionJob.Snapshot snapshot,String type,int step) throws IOException,JRException {
        if(algorithm==null || snapshot==null || !algorithm.id.equals(snapshot.algorithm())) {
            throw new IllegalArgumentException("The requested execution is not available.");
        }
        if(snapshot.events().isEmpty() || step<0 || step>=snapshot.events().size()) {
            throw new IllegalArgumentException("The displayed playback step is not available for this execution.");
        }
        Trace.Event displayed=snapshot.events().get(step);
        boolean finalTraceStep=step==snapshot.events().size()-1 && "complete".equals(displayed.type());
        boolean finalStep="Completed".equals(snapshot.status()) && finalTraceStep;
        String title;
        String status;
        String label;
        String analysis;
        switch(type) {
            case "completed" -> {
                if(!finalStep)throw new IllegalArgumentException("The completed report is available only after the final playback step.");
                title="ALGORITHM EXECUTION REPORT";status="Completed";label="FINAL OUTPUT";
                analysis=snapshot.analysis().explanation();
            }
            case "progress" -> {
                if(!("Running".equals(snapshot.status()) || "Completed".equals(snapshot.status())) || finalTraceStep) {
                    throw new IllegalArgumentException("A progress report is available only before the final playback step.");
                }
                title="PARTIAL PLAYBACK REPORT";status="Playback in progress";
                label="CURRENT PLAYBACK ARRAY - INCOMPLETE; NOT A SUCCESSFUL OUTPUT";
                analysis="Report data is limited to displayed playback step "+(step+1)+" of "+snapshot.events().size()
                        +". The final output is omitted until the final trace step is displayed.";
            }
            case "partial" -> {
                if(!"Stopped".equals(snapshot.status()))throw new IllegalArgumentException("A partial execution report requires an execution stopped by the user.");
                title="PARTIAL EXECUTION REPORT";status="Stopped by User";
                label="CURRENT PLAYBACK ARRAY - INCOMPLETE; NOT A SUCCESSFUL OUTPUT";
                analysis="Execution was stopped by the user before completion. Report data is limited to displayed playback step "
                        +(step+1)+" of "+snapshot.events().size()+".";
            }
            case "failure" -> {
                if(!"Failed".equals(snapshot.status()))throw new IllegalArgumentException("A failure report requires a failed execution.");
                title="FAILURE REPORT";status="Failed";
                label="LAST DISPLAYED ARRAY STATE - NOT A SUCCESSFUL OUTPUT";
                analysis="Execution failed before completion. Report data is limited to displayed playback step "
                        +(step+1)+" of "+snapshot.events().size()+".";
            }
            default -> throw new IllegalArgumentException("Choose a report type that matches the execution status.");
        }
        String lastOperation="ready".equals(displayed.type())?"No algorithm operation completed by this playback step.":displayed.message();
        analysis+=" Last operation shown: "+lastOperation;
        if(snapshot.errorDetails()!=null) analysis+=" Error details: "+snapshot.errorDetails();
        var a=snapshot.analysis();
        boolean completed=finalStep && "completed".equals(type);
        List<Trace.Event> displayedEvents=List.copyOf(snapshot.events().subList(0,step+1));
        return render(algorithm,new ReportData(algorithm.id,status,title,label,snapshot.input(),
                completed?displayed.array():null,displayed.array(),snapshot.target(),
                completed?snapshot.foundIndex():-1,displayed.elapsedMicros(),displayed.metrics(),
                completed?a.best():"Not available before playback completes",
                completed?a.average():"Not available before playback completes",
                completed?a.worst():"Not available before playback completes",
                completed?a.space():"Not available before playback completes",
                completed?a.caseLabel():"Playback incomplete",
                completed?a.observed():"Not available",analysis,lastOperation,snapshot.errorDetails(),
                displayedEvents,step));
    }

    private byte[] render(Algorithm algorithm,ReportData execution) throws IOException,JRException {

        Map<String, Object> parameters = new HashMap<>();
        parameters.put("generatedAt", LocalDateTime.now().format(GENERATED_AT));
        parameters.put("reportSubtitle",execution.reportTitle());
        parameters.put("executionStatus",execution.status());
        parameters.put("playbackPosition","Displayed step "+(execution.playbackStep()+1)+" of "+execution.events().size());
        parameters.put("metricsHeading","Completed".equals(execution.status())?"FINAL EXECUTION METRICS":"METRICS THROUGH DISPLAYED STEP");
        parameters.put("algorithmName", algorithm.name);
        parameters.put("algorithmDescription", pdfText(algorithm.description));
        parameters.put("inputDataset", Arrays.toString(execution.input()));
        parameters.put("stateLabel",execution.stateLabel());
        parameters.put("outputDataset", Arrays.toString(execution.output()==null?execution.currentArray():execution.output()));
        String executionNote="Completed".equals(execution.status())
                ? (algorithm.search()?"Target " + execution.target() + (execution.foundIndex() < 0
                    ? " was not found." : " was found at index " + execution.foundIndex() + "."):"")
                : "Stopped".equals(execution.status())
                    ? "LAST COMPLETED STEP: " + execution.lastOperation()
                    : "ERROR DETAILS: " + execution.errorDetails();
        parameters.put("searchResult",pdfText(executionNote));
        parameters.put("comparisons", Long.toString(execution.metrics().comparisons()));
        parameters.put("swaps", Long.toString(execution.metrics().swaps()));
        parameters.put("writes", Long.toString(execution.metrics().writes()));
        parameters.put("iterations", Long.toString(execution.metrics().iterations()));
        parameters.put("recursiveCalls", isRecursive(algorithm)
                ? Long.toString(execution.metrics().recursiveCalls()) : "N/A (non-recursive)");
        parameters.put("executionTime", String.format(Locale.ROOT, "%.2f microseconds through displayed step", execution.executionMicros()));
        parameters.put("bestComplexity", pdfText(execution.bestComplexity()));
        parameters.put("averageComplexity", pdfText(execution.averageComplexity()));
        parameters.put("worstComplexity", pdfText(execution.worstComplexity()));
        parameters.put("spaceComplexity", pdfText(execution.spaceComplexity()));
        parameters.put("caseLabel", pdfText(execution.caseLabel()));
        parameters.put("observedComplexity", pdfText(execution.observedComplexity()));
        parameters.put("analysisExplanation", pdfText(execution.analysisExplanation()));
        parameters.put("operationGraph",ReportVisuals.operationGraph(execution.events()));
        ReportVisuals.TreeImage tree=ReportVisuals.tree(algorithm,execution.events(),execution.playbackStep());
        parameters.put("treeVisualization",tree.image());
        parameters.put("treeDescription",pdfText(tree.description()));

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
