package studio.algo.algorithm;

import studio.algo.model.Algorithm;
import studio.algo.trace.Trace;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Original Core Java implementations; no library sorting or searching. */
public final class AlgorithmRunner {
    public Trace run(Algorithm algorithm,int[] input,int target,boolean recording) {
        return run(algorithm,input,target,recording,()->false,event->{});
    }
    public Trace run(Algorithm algorithm,int[] input,int target,boolean recording,BooleanSupplier cancellationRequested,Consumer<Trace.Event> eventListener) {
        Trace t=new Trace(input,recording,cancellationRequested,eventListener);t.emit("ready",0,"Dataset loaded. Start the execution to explore each operation.");
        switch(algorithm) {
            case BUBBLE -> bubble(t); case SELECTION -> selection(t); case INSERTION -> insertion(t);
            case MERGE -> merge(t,0,t.a.length-1,-1,0);case QUICK -> quick(t,0,t.a.length-1,-1,0);
            case HEAP -> heap(t);case LINEAR -> linear(t,target);case BINARY -> binary(t,target);
        }
        t.finish(algorithm.search());return t;
    }
    private void bubble(Trace t) {
        for(int end=t.a.length-1;end>0;end--) {
            t.iteration(1,"Begin a pass through indices 0 to " + end + ".");boolean changed=false;
            t.emit("state",2,"Reset the changed flag.");
            for(int j=0;j<end;j++) {
                t.iteration(3,"Inspect the next adjacent pair.",j,j+1);
                if(t.compare(j,j+1,4)>0) {t.swap(j,j+1,5);changed=true;}
            }
            t.settled[end]=true;t.emit("sorted",6,"The largest remaining value is settled at index " + end + ".",end);
            t.emit("check",7,changed ? "Values moved; another pass may be needed." : "No exchanges: the entire array is sorted.");
            if(!changed) break;
        }
    }
    private void selection(Trace t) {
        for(int i=0;i<t.a.length-1;i++) {
            t.iteration(1,"Select the value for index " + i + ".",i);int min=i;t.emit("select",2,"Start with the first unsorted value.",min);
            for(int j=i+1;j<t.a.length;j++) {
                t.iteration(3,"Inspect the next candidate.",j,min);
                if(t.compare(j,min,4)<0) {min=j;t.emit("select",5,"A smaller candidate becomes the minimum.",min);}
            }
            t.swap(i,min,6);t.settled[i]=true;t.emit("sorted",7,"The smallest remaining value is now settled.",i);
        }
    }
    private void insertion(Trace t) {
        for(int i=1;i<t.a.length;i++) {
            t.iteration(1,"Insert the value at index " + i + " into the ordered prefix.",i);int key=t.a[i],j=i-1;
            t.emit("select",2,"Hold key " + key + " while larger values shift right.",i);
            while(j>=0) {
                if(t.compareValue(j,key,3,"Compare " + t.a[j] + " with held key " + key + ".")<=0) break;
                t.iteration(4,"Shift a larger value to make room.",j);t.write(j+1,t.a[j],4,"Shift " + t.a[j] + " one position right.");j--;
            }
            t.write(j+1,key,5,"Place held key " + key + " at index " + (j+1) + ".");t.emit("prefix",6,"Prefix [0 … " + i + "] is ordered, but may move in later iterations.");
        }
    }
    private void merge(Trace t,int l,int h,int parent,int depth) {
        int id=t.enter(l,h,parent,depth,1);
        if(l>=h) {t.emit("base",2,"A range of at most one value is already ordered.");t.leave(id,l,h,2);return;}
        int mid=l+(h-l)/2;t.emit("split",3,"Divide at index " + mid + ".",mid);
        t.emit("recurse",4,"Recurse into the left half.");merge(t,l,mid,id,depth+1);
        t.node=id;t.low=l;t.high=h;t.emit("recurse",5,"Recurse into the right half.");merge(t,mid+1,h,id,depth+1);
        t.node=id;t.low=l;t.high=h;int[] buffer=new int[h-l+1];
        for(int i=l;i<=h;i++) {t.iteration(6,"Copy index " + i + " to the merge buffer.",i);buffer[i-l]=t.a[i];t.bufferWrite(buffer[i-l],6,"Copy index " + i + " to the merge buffer.",i);}
        t.emit("merge",6,"Merge the two ordered halves [" + l + " … " + mid + "] and [" + (mid+1) + " … " + h + "].");
        int i=0,j=mid-l+1,leftEnd=mid-l,k=l;
        while(i<=leftEnd && j<buffer.length) {
            t.iteration(7,"Choose the next value from the merge buffer.");t.comparisons++;
            t.emit("compare",7,"Compare buffered values " + buffer[i] + " and " + buffer[j] + ".",l+i,l+j);
            int v=buffer[i]<=buffer[j] ? buffer[i++] : buffer[j++];t.write(k++,v,8,"Write " + v + " from the merge buffer.");
        }
        while(i<=leftEnd) {t.iteration(9,"Copy the remaining left value.");t.write(k++,buffer[i++],9,"Copy remaining value from the left buffer.");}
        while(j<buffer.length) {t.iteration(9,"Copy the remaining right value.");t.write(k++,buffer[j++],9,"Copy remaining value from the right buffer.");}
        t.leave(id,l,h,9);
    }
    private void quick(Trace t,int l,int h,int parent,int depth) {
        int id=t.enter(l,h,parent,depth,1);
        if(l>=h) {if(l==h)t.settled[l]=true;t.emit("base",2,"The range needs no partitioning.");t.leave(id,l,h,2);return;}
        int pivot=t.a[h],boundary=l;t.emit("partition",3,"Choose last value " + pivot + " as the pivot.",h);
        for(int j=l;j<h;j++) {
            t.iteration(4,"Inspect the next value against pivot " + pivot + ".",j,h);
            if(t.compare(j,h,5)<=0) {t.swap(j,boundary,6);boundary++;}
        }
        t.swap(boundary,h,7);t.settled[boundary]=true;t.emit("partition",7,"Pivot is settled at index " + boundary + ".",boundary);
        t.emit("recurse",8,"Sort the partition left of the pivot.");quick(t,l,boundary-1,id,depth+1);
        t.node=id;t.low=l;t.high=h;t.emit("recurse",9,"Sort the partition right of the pivot.");quick(t,boundary+1,h,id,depth+1);
        t.leave(id,l,h,9);
    }
    private void heap(Trace t) {
        for(int i=t.a.length/2-1;i>=0;i--) {t.iteration(1,"Build the max heap from root " + i + ".",i);t.emit("heap",2,"Restore the heap property below this root.",i);heapify(t,t.a.length,i,-1,0);}
        for(int end=t.a.length-1;end>0;end--) {
            t.iteration(3,"Extract the maximum into index " + end + ".");t.swap(0,end,4);t.settled[end]=true;t.heapSize=end;
            t.emit("sorted",4,"Index " + end + " is outside the active heap and permanently sorted.",end);
            t.emit("heap",5,"Restore the smaller max heap.",0);heapify(t,end,0,-1,0);
        }
    }
    private void heapify(Trace t,int size,int root,int parent,int depth) {
        int id=t.enter(root,size-1,parent,depth,6);t.heapSize=size;int largest=root,left=root*2+1,right=left+1;
        if(left<size && t.compare(left,largest,7)>0) largest=left;
        if(right<size && t.compare(right,largest,7)>0) largest=right;
        if(largest!=root) {t.swap(root,largest,8);t.emit("recurse",9,"Continue heapifying below index " + largest + ".",largest);heapify(t,size,largest,id,depth+1);}
        t.leave(id,root,size-1,6);
    }
    private void linear(Trace t,int target) {
        for(int i=0;i<t.a.length;i++) {
            t.iteration(1,"Visit index " + i + ".",i);t.visited[i]=true;
            if(t.compareValue(i,target,2,"Compare " + t.a[i] + " with target " + target + ".")==0) {
                t.result=i;t.settled[i]=true;t.emit("found",3,"Found " + target + " at index " + i + ".",i);return;
            }
        }
        t.emit("missing",4,"Every value was checked; the target is absent.");
    }
    private void binary(Trace t,int target) {
        int l=0,h=t.a.length-1;t.emit("range",1,"Search the entire sorted array.");
        while(l<=h) {
            t.low=l;t.high=h;t.iteration(2,"Search the inclusive range [" + l + " … " + h + "].");int mid=l+(h-l)/2;
            t.emit("select",3,"Inspect midpoint " + mid + ".",mid);t.visited[mid]=true;
            if(t.compareValue(mid,target,4,"Check whether " + t.a[mid] + " equals target " + target + ".")==0) {
                t.result=mid;t.settled[mid]=true;t.emit("found",4,"Target found at midpoint " + mid + ".",mid);return;
            }
            if(t.compareValue(mid,target,5,"Determine which half can contain target " + target + ".")<0) {l=mid+1;t.low=l;t.emit("range",6,"Discard the midpoint and the left half.");}
            else {h=mid-1;t.high=h;t.emit("range",7,"Discard the midpoint and the right half.");}
        }
        t.emit("missing",8,"The search interval is empty; the target is absent.");
    }
}
