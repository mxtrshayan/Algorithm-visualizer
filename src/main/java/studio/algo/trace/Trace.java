package studio.algo.trace;

import java.util.ArrayList;
import java.util.List;

/** A request-local execution context. All trace snapshots are immutable copies. */
public final class Trace {
    public record Metrics(long comparisons, long swaps, long writes, long iterations, long recursiveCalls) {}
    public record Event(String type, int line, String message, int[] array, int[] active,
                        boolean[] settled, boolean[] visited, int low, int high, int node, int heapSize, Metrics metrics) {}
    public static final class CallNode {
        public final int id, parent, low, high, depth, startStep;
        public int endStep;
        CallNode(int id,int parent,int low,int high,int depth,int step) {
            this.id=id;this.parent=parent;this.low=low;this.high=high;this.depth=depth;this.startStep=step;this.endStep=Integer.MAX_VALUE;
        }
    }
    public final int[] a;
    public final boolean[] settled, visited;
    public final List<Event> events=new ArrayList<>();
    public final List<CallNode> tree=new ArrayList<>();
    public long comparisons, swaps, writes, iterations, recursiveCalls;
    public int low, high, node=-1, heapSize, result=-1;
    private final boolean recording;
    public Trace(int[] input, boolean recording) {
        a=input.clone(); settled=new boolean[a.length];visited=new boolean[a.length];this.recording=recording;low=0;high=a.length-1;heapSize=a.length;
    }
    public Metrics metrics() { return new Metrics(comparisons,swaps,writes,iterations,recursiveCalls); }
    public void emit(String type,int line,String message,int... active) {
        if(recording) events.add(new Event(type,line,message,a.clone(),active,settled.clone(),visited.clone(),low,high,node,heapSize,metrics()));
    }
    public int compare(int x,int y,int line) {
        comparisons++;emit("compare",line,"Compare " + a[x] + " at index " + x + " with " + a[y] + " at index " + y + ".",x,y);
        return Integer.compare(a[x],a[y]);
    }
    public int compareValue(int index,int value,int line,String detail) {
        comparisons++;emit("compare",line,detail,index);return Integer.compare(a[index],value);
    }
    public void swap(int i,int j,int line) {
        if(i==j) { emit("position",line,"Index " + i + " is already in the correct position for this operation.",i);return; }
        int temp=a[i];a[i]=a[j];a[j]=temp;swaps++;writes+=2;
        emit("swap",line,"Exchange indices " + i + " and " + j + ".",i,j);
    }
    public void write(int i,int value,int line,String detail) { a[i]=value;writes++;emit("write",line,detail,i); }
    public void iteration(int line,String detail,int... active) { iterations++;emit("iteration",line,detail,active); }
    public int enter(int l,int h,int parent,int depth,int line) {
        recursiveCalls++;low=l;high=h;
        if(recording) { node=tree.size();tree.add(new CallNode(node,parent,l,h,depth,events.size())); }
        emit("call",line,"Enter recursive call on [" + l + " … " + h + "] at depth " + depth + ".");return node;
    }
    public void leave(int id,int l,int h,int line) {
        node=id;low=l;high=h;emit("return",line,"Return from range [" + l + " … " + h + "].");
        if(recording) tree.get(id).endStep=events.size()-1;
    }
    public void finish(boolean searching) {
        if(!searching) for(int i=0;i<a.length;i++) settled[i]=true;
        emit("complete",0,searching ? (result<0 ? "Target not found. The search is complete." : "Target found at index " + result + ".") : "Every value is in order. Sorting complete.");
    }
}
