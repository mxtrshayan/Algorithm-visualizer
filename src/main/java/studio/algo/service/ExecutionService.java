package studio.algo.service;

import studio.algo.algorithm.AlgorithmRunner;
import studio.algo.analysis.ComplexityAnalyzer;
import studio.algo.dataset.DatasetService;
import studio.algo.model.Algorithm;
import studio.algo.trace.Trace;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class ExecutionService {
    public record Execution(String algorithm,int[] input,int[] output,int target,int foundIndex,double executionMicros,
                            Trace.Metrics metrics,List<Trace.Event> events,List<Trace.CallNode> tree,ComplexityAnalyzer.Analysis analysis) {}
    private static volatile long timingSink;
    public Execution execute(Algorithm algorithm,int[] input,int target) {
        validate(algorithm,input);
        AlgorithmRunner runner=new AlgorithmRunner();
        for(int i=0;i<3;i++) timingSink=runner.run(algorithm,input,target,false).comparisons;
        long elapsed=0;
        for(int i=0;i<7;i++) {long start=System.nanoTime();Trace sample=runner.run(algorithm,input,target,false);elapsed+=System.nanoTime()-start;timingSink=sample.comparisons+sample.a[0];}
        Trace trace=runner.run(algorithm,input,target,true);
        return result(algorithm,input,target,trace,elapsed/7000.0,false);
    }

    public Execution executeTraced(Algorithm algorithm,int[] input,int target,BooleanSupplier cancellationRequested,
                                   Consumer<Trace.Event> eventListener) {
        validate(algorithm,input);
        long start=System.nanoTime();
        Trace trace=new AlgorithmRunner().run(algorithm,input,target,true,cancellationRequested,eventListener);
        double elapsed=(System.nanoTime()-start)/1000.0;
        return result(algorithm,input,target,trace,elapsed,true);
    }

    public static void validate(Algorithm algorithm,int[] input) {
        if(algorithm==null || input==null) throw new IllegalArgumentException("Choose an algorithm and dataset.");
        DatasetService.validateSize(input.length);
        if(algorithm==Algorithm.BINARY && !DatasetService.ascending(input)) throw new IllegalArgumentException("Binary Search requires ascending input. Run a sorting algorithm first and choose ‘Use sorted result’, or enter an already sorted dataset.");
    }

    private Execution result(Algorithm algorithm,int[] input,int target,Trace trace,double elapsedMicros,boolean tracedTiming) {
        var analysis=new ComplexityAnalyzer().analyze(algorithm,input,trace);
        if(tracedTiming) analysis=new ComplexityAnalyzer.Analysis(analysis.best(),analysis.average(),analysis.worst(),
                analysis.space(),analysis.caseLabel(),analysis.observed(),analysis.explanation(),
                "Actual instrumented Java trace run measured with System.nanoTime(). Includes trace snapshots and counters; excludes validation, JSON serialization, network transfer, and animation.",
                analysis.metricNote(),analysis.growth());
        return new Execution(algorithm.id,input.clone(),trace.a.clone(),target,trace.result,elapsedMicros,
                trace.metrics(),trace.events,trace.tree,analysis);
    }
}
