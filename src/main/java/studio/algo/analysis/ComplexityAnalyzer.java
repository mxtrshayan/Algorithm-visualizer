package studio.algo.analysis;

import studio.algo.model.Algorithm;
import studio.algo.trace.Trace;
import studio.algo.dataset.DatasetService;
import java.util.List;
import java.util.ArrayList;

public final class ComplexityAnalyzer {
    public record CurvePoint(int n,double constant,double logarithmic,double linear,double linearithmic,double quadratic) {}
    public record Analysis(String best,String average,String worst,String space,String caseLabel,String observed,String explanation,
                           String timingNote,String metricNote,List<CurvePoint> growth) {}
    public Analysis analyze(Algorithm a,int[] input,Trace t) {
        int n=input.length;boolean ascending=DatasetService.ascending(input),descending=true,allEqual=true;
        for(int i=1;i<n;i++) {if(input[i]>=input[i-1])descending=false;if(input[i]!=input[0])allEqual=false;}
        String label="Input-dependent execution",observed="See operation counts",why="A single finite run does not establish an asymptotic bound. The counts show the actual work for this dataset.";
        if(n<=1) {label="Trivial input";observed="O(1)";why="At most one element requires only constant work.";}
        else switch(a) {
            case LINEAR -> {
                if(t.result==0) {label="Best case";observed="O(1)";why="The first value matches the target, so exactly one equality comparison is needed.";}
                else if(t.result<0 || t.result==n-1) {label="Worst case";observed="O(n)";why="The target is absent or at the last index, so all " + n + " values must be checked.";}
                else {label="Early match";observed="O(k), k = " + (t.result+1);why="The target occurs at index " + t.result + ". Linear Search checks " + (t.result+1) + " values. This is not a claim of average-case behavior.";}
            }
            case BINARY -> {
                int maxProbes=32-Integer.numberOfLeadingZeros(n);
                if(t.iterations==1 && t.result>=0) {label="Best case";observed="O(1)";why="The first midpoint matches the target. Sorted-input validation is a separate O(n) preprocessing step.";}
                else {label=t.iterations==maxProbes ? "Maximum probe depth" : "Logarithmic search";observed="O(log n) upper bound";why="Each probe discards at least half the remaining interval. This run used " + t.iterations + " midpoint probes and " + t.comparisons + " value comparisons (equality and direction are counted separately). Sorted-input validation costs O(n), outside the search timing.";}
            }
            case BUBBLE,INSERTION -> {
                if(ascending) {label="Best case";observed="O(n)";why=a==Algorithm.BUBBLE ? "The array is already ordered. The first pass makes n − 1 comparisons and no swaps, triggering the early exit." : "The ordered prefix accepts every next key immediately. Exactly n − 1 key comparisons are needed.";}
                else if(descending) {label="Worst case";observed="O(n²)";why="Strict descending order forces n(n − 1)/2 " + (a==Algorithm.BUBBLE ? "comparisons and adjacent swaps." : "shifts of larger values.");}
                else {observed="O(n²) upper bound";why="Existing order reduces some work. There are " + t.comparisons + " value comparisons and " + t.writes + " writes in this execution; a mixed dataset alone does not justify an average-case classification.";}
            }
            case SELECTION -> {label="Fixed comparison count";observed="Θ(n²)";why="Selection Sort always scans the remaining suffix: n(n − 1)/2 = " + ((long)n*(n-1)/2) + " comparisons, regardless of input order. Only actual exchanges count as swaps.";}
            case MERGE -> {label="Balanced divide and conquer";observed="Θ(n log n)";why="The ranges split by position, regardless of their values. Every level copies and merges all values. Buffer writes are included; the trace's snapshot storage is excluded from theoretical auxiliary space.";}
            case QUICK -> {
                if(t.comparisons==(long)n*(n-1)/2) {label="Worst case";observed="Θ(n²)";why="Every partition leaves a subproblem of size one less. With the last-element pivot, this run reaches the maximum n(n − 1)/2 comparisons and linear recursion depth.";}
                else {label="Partition-dependent execution";observed="O(n²) worst-case bound";why="The last-element pivot creates partitions determined by the values. Balanced partitions yield O(n log n); skewed partitions can yield O(n²). The recursion tree shows the actual split sizes.";}
            }
            case HEAP -> {label=allEqual ? "Equal-value best case" : "Heap construction and extraction";observed=allEqual ? "Θ(n) for equal values" : "O(n log n) upper bound";why=allEqual ? "Equal children never require a downward heapify swap. Each extraction needs constant heap repair, giving linear work in this implementation." : "Bottom-up heap construction takes O(n). Each extraction repairs at most a logarithmic-height path. Recursive heapify uses O(log n) stack space; an iterative variant could use O(1).";}
        }
        List<CurvePoint> growth=new ArrayList<>();for(int i=1;i<=80;i++) {double log=Math.log(i)/Math.log(2);growth.add(new CurvePoint(i,1,log,i,i*log,(double)i*i));}
        return new Analysis(a.best,a.average,a.worst,a.space,label,observed,why,
            "Mean of 7 untraced Java runs after 3 warmups. Includes instrumentation counters and explanatory-message construction; excludes input validation, trace snapshots, JSON, network, and animation. Small-input JVM timings are noisy, not a benchmark.",
            "Comparisons count value predicates, not loop bounds. Swaps exclude self-exchanges. Writes include merge-buffer copies. Iterations count executed loop bodies; recursive calls include initial and base-case calls. Trace storage is additional to algorithm space. Average cases assume conventional random input/target distributions.",growth);
    }
}
