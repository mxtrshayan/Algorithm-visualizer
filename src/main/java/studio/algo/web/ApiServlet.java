package studio.algo.web;

import com.google.gson.Gson;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import studio.algo.dataset.DatasetService;
import studio.algo.model.Algorithm;
import studio.algo.service.ExecutionService;
import studio.algo.service.ExecutionJob;
import studio.algo.trace.Trace;
import studio.algo.report.PdfReportService;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@WebServlet("/api/*")
@MultipartConfig(maxFileSize=3*1024*1024,maxRequestSize=4*1024*1024,fileSizeThreshold=1024*1024)
public final class ApiServlet extends HttpServlet {
    private static final String REPORT_SESSION_ATTRIBUTE=ApiServlet.class.getName()+".lastExecutionReport";
    private static final String JOB_SESSION_ATTRIBUTE=ApiServlet.class.getName()+".currentExecution";
    private final Gson gson=new Gson();
    private final DatasetService datasets=new DatasetService();
    private final ExecutorService workers=Executors.newFixedThreadPool(2,r->{Thread thread=new Thread(r,"algo-execution");thread.setDaemon(true);return thread;});
    @Override protected void doGet(HttpServletRequest req,HttpServletResponse res) throws IOException {
        if("/poll".equals(req.getPathInfo())) {
            ExecutionJob job=currentJob(req.getSession(false),req.getParameter("executionId"),res);
            if(job!=null) {
                try {send(res,200,job.snapshot(parseOffset(req.getParameter("from"))));}
                catch(IllegalArgumentException ex) {send(res,400,Map.of("error",ex.getMessage()));}
            }
            return;
        }
        if(!"/algorithms".equals(req.getPathInfo())) {send(res,404,Map.of("error","Endpoint not found."));return;}
        List<Map<String,Object>> catalog=new ArrayList<>();
        for(Algorithm a:Algorithm.values()) {
            Map<String,Object> row=new LinkedHashMap<>();row.put("id",a.id);row.put("name",a.name);row.put("description",a.description);row.put("search",a.search());row.put("stable",a.stable);row.put("pseudocode",a.pseudocode);row.put("best",a.best);row.put("average",a.average);row.put("worst",a.worst);row.put("space",a.space);catalog.add(row);
        }
        send(res,200,catalog);
    }
    @Override protected void doPost(HttpServletRequest req,HttpServletResponse res) throws IOException {
        req.setCharacterEncoding("UTF-8");
        try {
            // Force multipart parsing before getParameter: containers may otherwise suppress
            // an upload-limit exception and return missing parameters instead.
            if(req.getContentType()!=null && req.getContentType().toLowerCase(Locale.ROOT).startsWith("multipart/form-data")) req.getParts();
            switch(Objects.toString(req.getPathInfo(),"")) {
                case "/dataset" -> {
                    String mode=Objects.toString(req.getParameter("mode"),"manual");int[] data;
                    switch(mode) {
                        case "manual" -> data=datasets.manual(req.getParameter("data"));
                        case "random" -> data=datasets.random(datasets.number(req.getParameter("size")),datasets.number(req.getParameter("min")),datasets.number(req.getParameter("max")));
                        case "excel" -> {
                            Part file=req.getPart("file");if(file==null || file.getSize()==0)throw new IllegalArgumentException("Choose an Excel file to upload.");
                            try(var input=file.getInputStream()) {data=datasets.excel(input,file.getSubmittedFileName());} finally {file.delete();}
                        }
                        default -> throw new IllegalArgumentException("Choose a supported input method.");
                    }
                    send(res,200,Map.of("data",data,"size",data.length,"sorted",DatasetService.ascending(data)));
                }
                case "/execute" -> {
                    Algorithm a=Algorithm.fromId(req.getParameter("algorithm"));int[] data=datasets.manual(req.getParameter("data"));
                    int target=a.search() ? datasets.number(req.getParameter("target")) : 0;
                    HttpSession session=req.getSession();
                    invalidatePrevious(session);
                    var execution=new ExecutionService().execute(a,data,target);
                    session.setAttribute(REPORT_SESSION_ATTRIBUTE,PdfReportService.snapshot(a,execution));
                    send(res,200,execution);
                }
                case "/start" -> {
                    Algorithm a=Algorithm.fromId(req.getParameter("algorithm"));int[] data=datasets.manual(req.getParameter("data"));
                    int target=a.search()?datasets.number(req.getParameter("target")):0;
                    ExecutionService.validate(a,data);
                    HttpSession session=req.getSession();
                    invalidatePrevious(session);
                    ExecutionJob job=new ExecutionJob(a,data,target);session.setAttribute(JOB_SESSION_ATTRIBUTE,job);
                    try {
                        workers.execute(()->runJob(job));
                    } catch(java.util.concurrent.RejectedExecutionException ex) {
                        job.fail(ex);
                        send(res,503,Map.of("error","The execution service is busy. Please retry."));
                        return;
                    }
                    send(res,200,job.snapshot(0));
                }
                case "/stop" -> {
                    ExecutionJob job=currentJob(req.getSession(false),req.getParameter("executionId"),res);
                    if(job==null)return;
                    if(!job.requestStop()) {send(res,409,Map.of("error","This execution is no longer running."));return;}
                    send(res,200,job.snapshot(0));
                }
                case "/report" -> {
                    Algorithm a=Algorithm.fromId(req.getParameter("algorithm"));int[] data=datasets.manual(req.getParameter("data"));
                    int target=a.search() ? datasets.number(req.getParameter("target")) : 0;
                    HttpSession session=req.getSession(false);
                    Object cached=session==null ? null : session.getAttribute(REPORT_SESSION_ATTRIBUTE);
                    if(!(cached instanceof PdfReportService.ReportData execution)) {
                        send(res,400,Map.of("error","Run an algorithm before requesting a PDF report."));
                        return;
                    }
                    if(!a.id.equals(execution.algorithmId()) || !Arrays.equals(data,execution.input())
                            || target!=execution.target()) {
                        send(res,409,Map.of("error","The execution has changed. Run the algorithm again before requesting its report."));
                        return;
                    }
                    byte[] pdf;
                    try {
                        pdf=new PdfReportService().generate(a,execution);
                    } catch(Exception ex) {
                        getServletContext().log("PDF report generation failed",ex);
                        send(res,500,Map.of("error","The PDF report could not be generated. Please retry."));
                        return;
                    }
                    res.setStatus(200);res.setContentType("application/pdf");
                    res.setHeader("Content-Disposition","attachment; filename=\"algo-studio-"+a.id+"-report.pdf\"");
                    res.setHeader("Cache-Control","no-store");res.setHeader("X-Content-Type-Options","nosniff");
                    res.setContentLengthLong(pdf.length);res.getOutputStream().write(pdf);
                }
                case "/status-report" -> {
                    ExecutionJob job=currentJob(req.getSession(false),req.getParameter("executionId"),res);
                    if(job==null)return;
                    String type=Objects.toString(req.getParameter("type"),"");
                    byte[] pdf;
                    try {
                        int step=parsePlaybackStep(req.getParameter("step"));
                        var snapshot=job.snapshot(0);
                        pdf=new PdfReportService().generateStatusReport(job.algorithm(),snapshot,type,step);
                    } catch(IllegalArgumentException ex) {
                        send(res,409,Map.of("error",ex.getMessage()));
                        return;
                    } catch(Exception ex) {
                        getServletContext().log("Status PDF report generation failed",ex);
                        send(res,500,Map.of("error","The PDF report could not be generated. Please retry."));
                        return;
                    }
                    String suffix=switch(type){case "partial"->"partial";case "progress"->"progress";case "failure"->"failure";default->"report";};
                    res.setStatus(200);res.setContentType("application/pdf");
                    res.setHeader("Content-Disposition","attachment; filename=\"algo-studio-"+job.algorithm().id+"-"+suffix+".pdf\"");
                    res.setHeader("Cache-Control","no-store");res.setHeader("X-Content-Type-Options","nosniff");
                    res.setContentLengthLong(pdf.length);res.getOutputStream().write(pdf);
                }
                default -> send(res,404,Map.of("error","Endpoint not found."));
            }
        } catch(IllegalArgumentException ex) {send(res,400,Map.of("error",ex.getMessage()));}
          catch(IllegalStateException ex) {send(res,413,Map.of("error","The upload is too large. Maximum file size is 3 MB."));}
          catch(jakarta.servlet.ServletException ex) {send(res,400,Map.of("error","The multipart upload is malformed. Choose the file again and retry."));}
          catch(Exception ex) {getServletContext().log("Request failed",ex);send(res,500,Map.of("error","The request could not be processed. Check your input and try again."));}
    }
    @Override public void destroy() { workers.shutdownNow();super.destroy(); }
    private void runJob(ExecutionJob job) {
        try {
            var execution=new ExecutionService().executeTraced(job.algorithm(),job.input(),job.target(),job::stopRequested,job::append);
            job.complete(execution);
        } catch(Trace.ExecutionStoppedException ex) {
            job.stop();
        } catch(RuntimeException | AssertionError | LinkageError ex) {
            job.fail(ex);
            getServletContext().log("Algorithm execution failed",ex);
        }
    }
    private void invalidatePrevious(HttpSession session) {
        session.removeAttribute(REPORT_SESSION_ATTRIBUTE);
        Object previous=session.getAttribute(JOB_SESSION_ATTRIBUTE);
        if(previous instanceof ExecutionJob job) job.requestStop();
        session.removeAttribute(JOB_SESSION_ATTRIBUTE);
    }
    private ExecutionJob currentJob(HttpSession session,String id,HttpServletResponse res) throws IOException {
        Object value=session==null?null:session.getAttribute(JOB_SESSION_ATTRIBUTE);
        if(!(value instanceof ExecutionJob job) || id==null || !job.id().equals(id)) {
            send(res,409,Map.of("error","This execution is no longer available. Start a new execution."));
            return null;
        }
        return job;
    }
    private int parseOffset(String value) {
        if(value==null)return 0;
        try{return Math.max(0,Integer.parseInt(value));}
        catch(NumberFormatException ex){throw new IllegalArgumentException("The trace event cursor must be a whole number.");}
    }
    private int parsePlaybackStep(String value) {
        if(value==null)throw new IllegalArgumentException("Start playback and choose a displayed step before generating a report.");
        try {
            int step=Integer.parseInt(value);
            if(step<0)throw new IllegalArgumentException("The displayed playback step must be a non-negative whole number.");
            return step;
        } catch(NumberFormatException ex) {
            throw new IllegalArgumentException("The displayed playback step must be a whole number.");
        }
    }
    private void send(HttpServletResponse res,int status,Object body) throws IOException {
        res.setStatus(status);res.setContentType("application/json");res.setCharacterEncoding("UTF-8");res.setHeader("Cache-Control","no-store");gson.toJson(body,res.getWriter());
    }
}
