package studio.algo.model;

import java.util.List;

public enum Algorithm {
    BUBBLE("bubble", "Bubble Sort", "Adjacent comparisons. A little more order with every pass.", "O(n)", "O(n²)", "O(n²)", "O(1)", true,
        "for end = n − 1 down to 1", "  changed = false", "  for j = 0 to end − 1", "    if a[j] > a[j + 1]", "      swap(a[j], a[j + 1]); changed = true", "  mark end as sorted", "  if not changed: break"),
    SELECTION("selection", "Selection Sort", "Find the smallest value. Give it a permanent home.", "O(n²)", "O(n²)", "O(n²)", "O(1)", false,
        "for i = 0 to n − 2", "  minimum = i", "  for j = i + 1 to n − 1", "    if a[j] < a[minimum]", "      minimum = j", "  swap(a[i], a[minimum])", "  mark i as sorted"),
    INSERTION("insertion", "Insertion Sort", "Build a sorted prefix, one carefully placed value at a time.", "O(n)", "O(n²)", "O(n²)", "O(1)", true,
        "for i = 1 to n − 1", "  key = a[i]; j = i − 1", "  while j ≥ 0 and a[j] > key", "    a[j + 1] = a[j]; j = j − 1", "  a[j + 1] = key", "  prefix [0 … i] is ordered"),
    MERGE("merge", "Merge Sort", "Divide the problem. Merge the possibilities.", "O(n log n)", "O(n log n)", "O(n log n)", "O(n)", true,
        "mergeSort(low, high)", "  if low ≥ high: return", "  mid = low + (high − low) / 2", "  mergeSort(low, mid)", "  mergeSort(mid + 1, high)", "  copy both halves to a buffer", "  compare the next values in each half", "  write the smaller value to the array", "  copy any remaining values; return"),
    QUICK("quick", "Quick Sort", "One pivot. Two partitions. A smaller problem each time.", "O(n log n)", "O(n log n)", "O(n²)", "O(n) worst; O(log n) balanced", false,
        "quickSort(low, high)", "  if low ≥ high: return", "  pivot = a[high]; boundary = low", "  for j = low to high − 1", "    if a[j] ≤ pivot", "      swap(a[j], a[boundary]); boundary++", "  swap(a[boundary], a[high])", "  quickSort(low, boundary − 1)", "  quickSort(boundary + 1, high)"),
    HEAP("heap", "Heap Sort", "Build a max heap. Move its largest value into place.", "O(n) all equal; O(n log n) distinct", "O(n log n)", "O(n log n)", "O(log n)", false,
        "for root = floor(n / 2) − 1 down to 0", "  heapify(root, n)", "for end = n − 1 down to 1", "  swap(a[0], a[end]); mark end sorted", "  heapify(0, end)", "heapify(root, size):", "  compare root with each existing child", "  if a child is larger: swap with largest", "    heapify(largest, size)"),
    LINEAR("linear", "Linear Search", "Follow the sequence until your target comes into view.", "O(1)", "O(n)", "O(n)", "O(1)", false,
        "for i = 0 to n − 1", "  if a[i] == target", "    return i", "return not found"),
    BINARY("binary", "Binary Search", "An ordered array. Half the possibilities at every step.", "O(1)", "O(log n)", "O(log n)", "O(1)", false,
        "low = 0; high = n − 1", "while low ≤ high", "  mid = low + (high − low) / 2", "  if a[mid] == target: return mid", "  if a[mid] < target", "    low = mid + 1", "  else: high = mid − 1", "return not found");

    public final String id, name, description, best, average, worst, space;
    public final boolean stable;
    public final List<String> pseudocode;
    Algorithm(String id, String name, String description, String best, String average, String worst, String space, boolean stable, String... code) {
        this.id=id; this.name=name; this.description=description; this.best=best; this.average=average; this.worst=worst; this.space=space; this.stable=stable; this.pseudocode=List.of(code);
    }
    public boolean search() { return this==LINEAR || this==BINARY; }
    public static Algorithm fromId(String id) {
        for (Algorithm a: values()) if(a.id.equals(id)) return a;
        throw new IllegalArgumentException("Choose a supported algorithm.");
    }
}
