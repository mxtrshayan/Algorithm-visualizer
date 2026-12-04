package studio.algo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import studio.algo.algorithm.AlgorithmRunner;
import studio.algo.analysis.ComplexityAnalyzer;
import studio.algo.dataset.DatasetService;
import studio.algo.model.Algorithm;
import studio.algo.service.ExecutionService;
import studio.algo.trace.Trace;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class AlgorithmTest {
    private final AlgorithmRunner runner=new AlgorithmRunner();
    private void assertSortedPermutation(int[] input,int[] actual) {
        assertEquals(input.length,actual.length);
        for(int i=1;i<actual.length;i++)assertTrue(actual[i-1]<=actual[i],"Output must be nondecreasing");
        Map<Integer,Integer> expected=new HashMap<>(),found=new HashMap<>();
        for(int v:input)expected.merge(v,1,Integer::sum);for(int v:actual)found.merge(v,1,Integer::sum);assertEquals(expected,found,"Values and multiplicities must be preserved");
    }
    @ParameterizedTest @EnumSource(value=Algorithm.class,names={"BUBBLE","SELECTION","INSERTION","MERGE","QUICK","HEAP"})
    void sortsEdgeCasesAndRandomDatasets(Algorithm a) {
        List<int[]> cases=new ArrayList<>(List.of(new int[]{},new int[]{4},new int[]{2,1},new int[]{1,2},new int[]{0,0,0},new int[]{-1000000,1000000,-1,0},new int[]{5,4,3,2,1},new int[]{1,2,3,4,5},new int[]{3,-2,3,0,-2}));
        Random random=new Random(2091);for(int n=1;n<=80;n++){int[] values=new int[n];for(int i=0;i<n;i++)values[i]=random.nextInt(21)-10;cases.add(values);}
        for(int[] values:cases){int[] original=values.clone();Trace traced=runner.run(a,values,0,true),plain=runner.run(a,values,0,false);assertSortedPermutation(values,traced.a);assertArrayEquals(original,values,"Caller array is immutable");assertArrayEquals(traced.a,plain.a);assertEquals(traced.metrics(),plain.metrics());assertTrue(plain.events.isEmpty());assertEquals("ready",traced.events.getFirst().type());assertEquals("complete",traced.events.getLast().type());assertArrayEquals(values,traced.events.getFirst().array());assertArrayEquals(traced.a,traced.events.getLast().array());verifyTrace(traced);}
    }
    private void verifyTrace(Trace t) {
        long comparisons=0,swaps=0,iterations=0,calls=0;
        for(int i=0;i<t.events.size();i++){
            var e=t.events.get(i);for(int active:e.active())assertTrue(active>=0&&active<t.a.length);
            assertTrue(e.metrics().comparisons()>=comparisons);assertTrue(e.metrics().swaps()>=swaps);assertTrue(e.metrics().iterations()>=iterations);assertTrue(e.metrics().recursiveCalls()>=calls);
            if(e.type().equals("swap")){assertEquals(swaps+1,e.metrics().swaps());int[] before=t.events.get(i-1).array(),after=e.array();int x=e.active()[0],y=e.active()[1];assertEquals(before[x],after[y]);assertEquals(before[y],after[x]);for(int k=0;k<before.length;k++)if(k!=x&&k!=y)assertEquals(before[k],after[k]);}
            comparisons=e.metrics().comparisons();swaps=e.metrics().swaps();iterations=e.metrics().iterations();calls=e.metrics().recursiveCalls();
        }
        for(var node:t.tree){assertTrue(node.startStep<=node.endStep);assertTrue(node.endStep<t.events.size());if(node.parent>=0){var parent=t.tree.get(node.parent);assertEquals(parent.depth+1,node.depth);assertTrue(parent.startStep<node.startStep);assertTrue(parent.endStep>=node.endStep);}}
    }
    @Test void exactCountersAndClassifications() {
        int[] ordered={1,2,3,4,5},reversed={5,4,3,2,1};
        Trace bubble=runner.run(Algorithm.BUBBLE,ordered,0,true);assertEquals(4,bubble.comparisons);assertEquals(0,bubble.swaps);
        bubble=runner.run(Algorithm.BUBBLE,reversed,0,true);assertEquals(10,bubble.comparisons);assertEquals(10,bubble.swaps);
        Trace selection=runner.run(Algorithm.SELECTION,ordered,0,true);assertEquals(10,selection.comparisons);assertEquals(0,selection.swaps);
        Trace insertion=runner.run(Algorithm.INSERTION,reversed,0,true);assertEquals(10,insertion.comparisons);assertEquals(14,insertion.writes);assertEquals(0,insertion.swaps);
        Trace quick=runner.run(Algorithm.QUICK,ordered,0,true);assertEquals(10,quick.comparisons);assertEquals("Worst case",new ComplexityAnalyzer().analyze(Algorithm.QUICK,ordered,quick).caseLabel());
        Trace merge=runner.run(Algorithm.MERGE,ordered,0,true);assertEquals(9,merge.recursiveCalls);assertEquals(0,merge.swaps);
    }
    @Test void searchesEveryPositionAndMissingValues() {
        int[] input={-4,-1,0,2,2,9,17};
        for(Algorithm a:List.of(Algorithm.LINEAR,Algorithm.BINARY))for(int target=-6;target<=20;target++){
            Trace t=runner.run(a,input,target,true);int expected=-1;for(int i=0;i<input.length;i++)if(input[i]==target){expected=i;break;}
            if(expected<0)assertEquals(-1,t.result);else {assertTrue(t.result>=0);assertEquals(target,input[t.result]);if(a==Algorithm.LINEAR)assertEquals(expected,t.result);}
            assertArrayEquals(input,t.a);verifyTrace(t);
        }
        Trace best=runner.run(Algorithm.LINEAR,input,-4,true);assertEquals(1,best.comparisons);assertEquals("Best case",new ComplexityAnalyzer().analyze(Algorithm.LINEAR,input,best).caseLabel());
        Trace binaryBest=runner.run(Algorithm.BINARY,input,2,true);assertEquals(1,binaryBest.comparisons);assertEquals(1,binaryBest.iterations);
        assertThrows(IllegalArgumentException.class,()->new ExecutionService().execute(Algorithm.BINARY,new int[]{2,1},1));
    }
    @Test void timingAndGrowthAreGeneratedInJava() {
        var result=new ExecutionService().execute(Algorithm.MERGE,new int[]{7,4,1},0);assertTrue(result.executionMicros()>0);assertEquals(80,result.analysis().growth().size());assertEquals(6400,result.analysis().growth().getLast().quadratic());assertArrayEquals(new int[]{1,4,7},result.output());
    }
    @Test void maximalDescendingQuickSortTraceIsComplete() {
        int[] input=new int[80];for(int i=0;i<input.length;i++)input[i]=80-i;Trace t=runner.run(Algorithm.QUICK,input,0,true);assertEquals(3160,t.comparisons);assertEquals("complete",t.events.getLast().type());assertSortedPermutation(input,t.a);
    }
}
