package studio.algo;

import org.junit.jupiter.api.Test;
import studio.algo.model.Algorithm;
import studio.algo.service.ExecutionJob;
import studio.algo.service.ExecutionService;
import studio.algo.trace.Trace;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ExecutionLifecycleTest {
    @Test
    void stopCapturesOnlyCompletedTraceOperations() {
        int[] input={5,4,3,2,1};
        ExecutionJob job=new ExecutionJob(Algorithm.BUBBLE,input,0);
        ExecutionService service=new ExecutionService();

        assertThrows(Trace.ExecutionStoppedException.class,()->service.executeTraced(
                Algorithm.BUBBLE,input,0,job::stopRequested,event->{
                    job.append(event);
                    if(event.metrics().comparisons()==3)job.requestStop();
                }));
        job.stop();

        var snapshot=job.snapshot(0);
        Trace.Event last=snapshot.events().getLast();
        assertEquals("Stopped",snapshot.status());
        assertNull(snapshot.output());
        assertEquals(last.metrics(),snapshot.metrics());
        assertArrayEquals(last.array(),snapshot.currentArray());
        assertEquals(last.message(),snapshot.lastOperation());
        assertFalse(snapshot.events().stream().anyMatch(event->"complete".equals(event.type())));
        assertEquals(3,snapshot.metrics().comparisons());
        assertTrue(snapshot.metrics().swaps()>0);
    }

    @Test
    void pollingReturnsOnlyEventsAfterTheRequestedOffset() {
        ExecutionJob job=new ExecutionJob(Algorithm.MERGE,new int[]{3,1,2},0);
        List<Trace.Event> events=new ArrayList<>();
        var execution=new ExecutionService().executeTraced(Algorithm.MERGE,new int[]{3,1,2},0,()->false,event->{
            events.add(event);job.append(event);
        });
        job.complete(execution);
        var snapshot=job.snapshot(2);
        assertEquals(2,snapshot.eventOffset());
        assertEquals(events.subList(2,events.size()),snapshot.events());
        assertEquals("Completed",snapshot.status());
        assertEquals(events.size()-2,snapshot.tree().getFirst().endStep());
    }

    @Test
    void stopBeforeTheFirstOperationKeepsZeroMetricsAndOriginalArray() {
        int[] input={2,1};
        ExecutionJob job=new ExecutionJob(Algorithm.BUBBLE,input,0);
        job.requestStop();
        assertThrows(Trace.ExecutionStoppedException.class,()->new ExecutionService().executeTraced(
                Algorithm.BUBBLE,input,0,job::stopRequested,job::append));
        job.stop();
        var snapshot=job.snapshot(0);
        assertArrayEquals(input,snapshot.currentArray());
        assertEquals(new Trace.Metrics(0,0,0,0,0),snapshot.metrics());
        assertEquals("No operation completed.",snapshot.lastOperation());
    }

    @Test
    void failurePreservesAvailableStateAndError() {
        ExecutionJob job=new ExecutionJob(Algorithm.QUICK,new int[]{4,3,2,1},0);
        job.append(new Trace.Event("compare",5,"Compared pivot values.",new int[]{4,3,2,1},
                new int[]{0,3},new boolean[4],new boolean[4],0,3,0,4, -1,0,
                new Trace.Metrics(1,0,0,0,1),0));
        job.fail(new IllegalStateException("simulated failure"));

        var snapshot=job.snapshot(0);
        assertEquals("Failed",snapshot.status());
        assertArrayEquals(new int[]{4,3,2,1},snapshot.currentArray());
        assertNull(snapshot.output());
        assertEquals(1,snapshot.metrics().comparisons());
        assertEquals("simulated failure",snapshot.errorDetails());
    }
}
