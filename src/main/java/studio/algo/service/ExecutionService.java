package studio.algo.service;

import studio.algo.algorithm.AlgorithmRunner;
import studio.algo.analysis.ComplexityAnalyzer;
import studio.algo.dataset.DatasetService;
import studio.algo.model.Algorithm;
import studio.algo.trace.Trace;
import java.util.List;

public final class ExecutionService {
    public record Execution(String algorithm,int[] input,int[] output,int target,int foundIndex,double executionMicros,
                            Trace.Metrics metrics,List<Trace.Event> events,List<Trace.CallNode> tree,ComplexityAnalyzer.Analysis analysis) {}
    private static volatile long timingSink;
    public Execution execute(Algorithm algorithm,int[] input,int target) {
        DatasetService.validateSize(input.length);
        if(algorithm==Algorithm.BINARY && !DatasetService.ascending(input)) throw new IllegalArgumentException("Binary Search requires ascending input. Run a sorting algorithm first and choose ‘Use sorted result’, or enter an already sorted dataset.");
        AlgorithmRunner runner=new AlgorithmRunner();
        for(int i=0;i<3;i++) timingSink=runner.run(algorithm,input,target,false).comparisons;
        long elapsed=0;
        for(int i=0;i<7;i++) {long start=System.nanoTime();Trace sample=runner.run(algorithm,input,target,false);elapsed+=System.nanoTime()-start;timingSink=sample.comparisons+sample.a[0];}
        Trace trace=runner.run(algorithm,input,target,true);
        return new Execution(algorithm.id,input.clone(),trace.a.clone(),target,trace.result,elapsed/7000.0,trace.metrics(),trace.events,trace.tree,new ComplexityAnalyzer().analyze(algorithm,input,trace));
    }
}
