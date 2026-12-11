package studio.algo.service;

import studio.algo.analysis.ComplexityAnalyzer;
import studio.algo.model.Algorithm;
import studio.algo.trace.Trace;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

public final class ExecutionJob {
    private static final int YIELD_EVERY_EVENTS=128;
    private static final long YIELD_NANOS=1_000_000L;
    public record TreeNode(int id, int parent, int low, int high, int depth, int startStep, int endStep) {}
    public record Snapshot(String executionId, String status, String algorithm, String algorithmName,
                           String description, int[] input, int[] currentArray, int[] output,
                           int target, int foundIndex, double executionMicros, Trace.Metrics metrics,
                           List<Trace.Event> events, List<TreeNode> tree, String lastOperation,
                           String errorDetails, ComplexityAnalyzer.Analysis analysis, int eventOffset) {
        public Snapshot {
            input=input.clone();
            currentArray=currentArray.clone();
            output=output==null?null:output.clone();
            events=List.copyOf(events);
            tree=List.copyOf(tree);
        }
        @Override public int[] input() { return input.clone(); }
        @Override public int[] currentArray() { return currentArray.clone(); }
        @Override public int[] output() { return output==null?null:output.clone(); }
    }

    private final String id=UUID.randomUUID().toString();
    private final Algorithm algorithm;
    private final int[] input;
    private final int target;
    private final AtomicBoolean stopRequested=new AtomicBoolean();
    private final List<Trace.Event> events=new ArrayList<>();
    private final List<TreeNode> tree=new ArrayList<>();
    private final long startedAt=System.nanoTime();
    private String status="Running";
    private String lastOperation="No operation completed.";
    private String errorDetails;
    private int[] currentArray;
    private Trace.Metrics metrics=new Trace.Metrics(0,0,0,0,0);
    private ExecutionService.Execution completed;
    private double executionMicros;
    private long yieldedNanos;

    public ExecutionJob(Algorithm algorithm,int[] input,int target) {
        this.algorithm=algorithm;
        this.input=input.clone();
        this.currentArray=input.clone();
        this.target=target;
    }

    public String id() { return id; }
    public Algorithm algorithm() { return algorithm; }
    public int[] input() { return input.clone(); }
    public int target() { return target; }
    public boolean stopRequested() { return stopRequested.get(); }

    public synchronized void append(Trace.Event event) {
        Trace.Event recorded=new Trace.Event(event.type(),event.line(),event.message(),event.array(),event.active(),
                event.settled(),event.visited(),event.low(),event.high(),event.node(),event.heapSize(),
                event.parent(),event.depth(),event.metrics(),
                Math.max(0,event.elapsedMicros()-yieldedNanos/1000.0));
        events.add(recorded);
        currentArray=recorded.array().clone();
        metrics=recorded.metrics();
        if(!"ready".equals(recorded.type()))lastOperation=recorded.message();
        int step=events.size()-1;
        if("call".equals(recorded.type())) {
            tree.add(new TreeNode(recorded.node(),recorded.parent(),recorded.low(),recorded.high(),recorded.depth(),step,Integer.MAX_VALUE));
        } else if("return".equals(recorded.type()) && recorded.node()>=0 && recorded.node()<tree.size()) {
            TreeNode node=tree.get(recorded.node());
            tree.set(recorded.node(),new TreeNode(node.id(),node.parent(),node.low(),node.high(),node.depth(),node.startStep(),step));
        }
        if(events.size()%YIELD_EVERY_EVENTS==0 && !stopRequested.get()) {
            long yieldStart=System.nanoTime();
            LockSupport.parkNanos(YIELD_NANOS);
            yieldedNanos+=System.nanoTime()-yieldStart;
        }
    }

    public boolean requestStop() {
        synchronized(this) {
            if(!"Running".equals(status)) return false;
            stopRequested.set(true);
            return true;
        }
    }

    public synchronized void complete(ExecutionService.Execution execution) {
        if(!"Running".equals(status)) return;
        completed=execution;
        currentArray=execution.output().clone();
        metrics=execution.metrics();
        executionMicros=Math.max(0,execution.executionMicros()-yieldedNanos/1000.0);
        status="Completed";
        lastOperation="Algorithm execution completed.";
    }

    public synchronized void stop() {
        if(!"Running".equals(status)) return;
        status="Stopped";
        executionMicros=Math.max(0,(System.nanoTime()-startedAt-yieldedNanos)/1000.0);
    }

    public synchronized void fail(Throwable failure) {
        if(!"Running".equals(status)) return;
        status="Failed";
        executionMicros=Math.max(0,(System.nanoTime()-startedAt-yieldedNanos)/1000.0);
        errorDetails=failure.getMessage()==null?failure.getClass().getSimpleName():failure.getMessage();
    }

    public synchronized Snapshot snapshot(int from) {
        int offset=Math.max(0,Math.min(from,events.size()));
        double elapsed="Completed".equals(status)?executionMicros:(System.nanoTime()-startedAt)/1000.0;
        return new Snapshot(id,status,algorithm.id,algorithm.name,algorithm.description,input,currentArray,
                "Completed".equals(status)?completed.output():null,target,
                "Completed".equals(status)?completed.foundIndex():-1,elapsed,metrics,
                events.subList(offset,events.size()),tree,lastOperation,errorDetails,
                completed==null?null:completed.analysis(),offset);
    }

    public synchronized ExecutionService.Execution completedExecution() { return completed; }
}
