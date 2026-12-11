package studio.algo.report;

import studio.algo.model.Algorithm;
import studio.algo.trace.Trace;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ReportVisuals {
    private static final Color INK = new Color(37, 42, 58);
    private static final Color MUTED = new Color(105, 112, 135);
    private static final Color GRID = new Color(225, 228, 238);
    private static final Color[] SERIES = {
            new Color(75, 120, 213), new Color(222, 139, 61), new Color(59, 157, 128)
    };
    private static final int MAX_TREE_NODES = 31;
    private static final int MAX_TREE_DEPTH = 6;

    record TreeImage(BufferedImage image, String description) {}
    private record Node(String id, String parent, int depth, String label, String caption, String status, int order) {}
    private record Point(int x, int y) {}

    private ReportVisuals() {}

    static BufferedImage operationGraph(List<Trace.Event> events) {
        int width=1000,height=300,left=62,right=26,top=42,bottom=46;
        BufferedImage image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=image.createGraphics();
        try {
            prepare(g,width,height);
            long maximum=1;
            for(Trace.Event event:events) {
                Trace.Metrics m=event.metrics();
                maximum=Math.max(maximum,Math.max(m.comparisons(),Math.max(m.swaps(),m.writes())));
            }
            int chartWidth=width-left-right,chartHeight=height-top-bottom;
            g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,14));
            String[] names={"Comparisons","Swaps","Writes"};
            int legendX=left;
            for(int i=0;i<names.length;i++) {
                g.setColor(SERIES[i]);g.setStroke(new BasicStroke(3));g.drawLine(legendX,20,legendX+24,20);
                g.setColor(INK);g.drawString(names[i],legendX+31,25);legendX+=145;
            }
            g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,12));
            for(int i=0;i<=4;i++) {
                int y=top+i*chartHeight/4;
                long value=maximum-(maximum*i/4);
                g.setColor(GRID);g.setStroke(new BasicStroke(1));g.drawLine(left,y,width-right,y);
                g.setColor(MUTED);g.drawString(Long.toString(value),8,y+4);
            }
            g.setColor(INK);g.drawLine(left,top,left,height-bottom);g.drawLine(left,height-bottom,width-right,height-bottom);
            int last=events.size()-1;
            g.setColor(MUTED);
            g.drawString("Trace step 1",left,height-15);
            String finalStep="Trace step "+(last+1);
            g.drawString(finalStep,width-right-g.getFontMetrics().stringWidth(finalStep),height-15);
            if(last<1) {
                g.drawString("No completed trace operations yet.",left+12,top+24);
                return image;
            }
            for(int series=0;series<3;series++) {
                g.setColor(SERIES[series]);g.setStroke(new BasicStroke(2.5f));
                Point previous=null;
                int stride=Math.max(1,(events.size()-1)/700);
                for(int i=0;i<events.size();i+=stride) {
                    Point current=graphPoint(events,i,last,left,top,chartWidth,chartHeight,maximum,series);
                    if(previous!=null)g.drawLine(previous.x(),previous.y(),current.x(),current.y());
                    previous=current;
                }
                Point end=graphPoint(events,last,last,left,top,chartWidth,chartHeight,maximum,series);
                if(previous!=null)g.drawLine(previous.x(),previous.y(),end.x(),end.y());
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    static TreeImage tree(Algorithm algorithm,List<Trace.Event> events,int step) {
        if(algorithm!=Algorithm.MERGE && algorithm!=Algorithm.QUICK
                && algorithm!=Algorithm.HEAP && algorithm!=Algorithm.BINARY) {
            return new TreeImage(null,"Tree visualization is not applicable to "+algorithm.name+".");
        }
        List<Node> nodes=switch(algorithm) {
            case MERGE, QUICK -> recursionNodes(events,step);
            case HEAP -> heapNodes(events,step);
            case BINARY -> decisionNodes(events,step);
            default -> List.of();
        };
        int total=nodes.size();
        List<Node> visible=nodes.stream()
                .filter(node->node.depth()<=MAX_TREE_DEPTH)
                .sorted(Comparator.comparingInt(Node::depth).thenComparingInt(Node::order))
                .limit(MAX_TREE_NODES).toList();
        String note=total==0
                ? "No tree nodes have been created at this playback step."
                : "Trace-derived tree through step "+(step+1)+"; showing "+visible.size()+" of "+total+" nodes.";
        return new TreeImage(drawTree(visible),note);
    }

    private static Point graphPoint(List<Trace.Event> events,int index,int last,int left,int top,
                                   int chartWidth,int chartHeight,long maximum,int series) {
        Trace.Metrics m=events.get(index).metrics();
        long value=switch(series){case 0->m.comparisons();case 1->m.swaps();default->m.writes();};
        int x=left+(int)Math.round(index*(double)chartWidth/last);
        int y=top+chartHeight-(int)Math.round(value*(double)chartHeight/maximum);
        return new Point(x,y);
    }

    private static List<Node> recursionNodes(List<Trace.Event> events,int step) {
        Map<Integer,Trace.Event> calls=new LinkedHashMap<>();
        Set<Integer> returned=new HashSet<>();
        for(int i=0;i<=step && i<events.size();i++) {
            Trace.Event event=events.get(i);
            if("call".equals(event.type()))calls.put(event.node(),event);
            if("return".equals(event.type()))returned.add(event.node());
        }
        List<Node> nodes=new ArrayList<>();
        for(var entry:calls.entrySet()) {
            Trace.Event event=entry.getValue();
            int low=Math.max(0,event.low()),high=Math.min(event.array().length-1,event.high());
            String values=low<=high?abbreviate(event.array(),low,high):"";
            nodes.add(new Node("r"+entry.getKey(),event.parent()<0?null:"r"+event.parent(),event.depth(),
                    "["+event.low()+".."+event.high()+"]",values,
                    returned.contains(event.node())?"done":"active",event.low()));
        }
        return nodes;
    }

    private static List<Node> heapNodes(List<Trace.Event> events,int step) {
        if(events.isEmpty() || step<0 || step>=events.size())return List.of();
        Trace.Event event=events.get(step);
        List<Node> nodes=new ArrayList<>();
        for(int i=0;i<event.array().length;i++) {
            String status=i>=event.heapSize()?"excluded":event.active().length>0 && contains(event.active(),i)?"active":"pending";
            if(i<event.settled().length && event.settled()[i])status="done";
            nodes.add(new Node("h"+i,i==0?null:"h"+((i-1)/2),floorLog2(i+1),
                    Integer.toString(event.array()[i]),"index "+i,status,i));
        }
        return nodes;
    }

    private static List<Node> decisionNodes(List<Trace.Event> events,int step) {
        List<Node> nodes=new ArrayList<>();
        for(int i=0;i<=step && i<events.size();i++) {
            Trace.Event event=events.get(i);
            if("select".equals(event.type()) && event.line()==3 && event.active().length>0) {
                int mid=event.active()[0];
                nodes.add(new Node("b"+nodes.size(),nodes.isEmpty()?null:nodes.get(nodes.size()-1).id(),
                        nodes.size(),Integer.toString(event.array()[mid]),"mid "+mid,"active",mid));
            } else if(!nodes.isEmpty() && "range".equals(event.type())) {
                int index=nodes.size()-1;Node node=nodes.get(index);
                nodes.set(index,new Node(node.id(),node.parent(),node.depth(),node.label(),
                        event.message().contains("left half")?"go right":"go left","done",node.order()));
            } else if(!nodes.isEmpty() && "found".equals(event.type())) {
                int index=nodes.size()-1;Node node=nodes.get(index);
                nodes.set(index,new Node(node.id(),node.parent(),node.depth(),node.label(),"found","found",node.order()));
            } else if(!nodes.isEmpty() && "missing".equals(event.type())) {
                Node parent=nodes.get(nodes.size()-1);
                nodes.add(new Node("missing",parent.id(),parent.depth()+1,"Not found","","done",Integer.MAX_VALUE));
            }
        }
        return nodes;
    }

    private static BufferedImage drawTree(List<Node> nodes) {
        int width=1400,height=500,top=45,levelHeight=58,nodeWidth=82,nodeHeight=34;
        BufferedImage image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=image.createGraphics();
        try {
            prepare(g,width,height);
            if(nodes.isEmpty()) {
                g.setColor(MUTED);g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,22));
                g.drawString("No tree nodes at this step.",42,80);
                return image;
            }
            Map<String,Node> byId=new HashMap<>();
            Map<String,List<Node>> children=new HashMap<>();
            for(Node node:nodes) {
                byId.put(node.id(),node);
                if(node.parent()!=null && nodes.stream().anyMatch(parent->parent.id().equals(node.parent()))) {
                    children.computeIfAbsent(node.parent(),key->new ArrayList<>()).add(node);
                }
            }
            for(List<Node> list:children.values())list.sort(Comparator.comparingInt(Node::order));
            int leafCount=(int)nodes.stream().filter(node->children.getOrDefault(node.id(),List.of()).isEmpty()).count();
            int[] nextLeaf={0};
            Map<String,Point> positions=new HashMap<>();
            for(Node node:nodes)if(node.parent()==null || !byId.containsKey(node.parent()))
                layout(node,children,positions,nextLeaf,leafCount,width,top,levelHeight);
            g.setStroke(new BasicStroke(2));
            for(Node node:nodes) {
                Point parent=positions.get(node.parent()),child=positions.get(node.id());
                if(parent!=null && child!=null) {
                    g.setColor(new Color(174,181,198));
                    g.drawLine(parent.x(),parent.y()+nodeHeight/2,child.x(),child.y()-nodeHeight/2);
                }
            }
            for(Node node:nodes) {
                Point point=positions.get(node.id());
                if(point==null)continue;
                Color fill=switch(node.status()) {
                    case "done" -> new Color(222,242,235);
                    case "found" -> new Color(212,239,222);
                    case "excluded" -> new Color(239,240,244);
                    case "active" -> new Color(226,233,255);
                    default -> new Color(245,246,250);
                };
                g.setColor(fill);g.fill(new RoundRectangle2D.Float(point.x()-nodeWidth/2f,point.y()-nodeHeight/2f,nodeWidth,nodeHeight,12,12));
                g.setColor(node.status().equals("found")?new Color(37,137,86):new Color(126,135,160));
                g.setStroke(new BasicStroke(2));g.draw(new RoundRectangle2D.Float(point.x()-nodeWidth/2f,point.y()-nodeHeight/2f,nodeWidth,nodeHeight,12,12));
                g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,17));g.setColor(INK);
                drawCentered(g,fit(g.getFontMetrics(),node.label(),nodeWidth-8),point.x(),point.y()-1);
                g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,12));g.setColor(MUTED);
                String caption=fit(g.getFontMetrics(),node.caption(),nodeWidth-8);
                drawCentered(g,caption,point.x(),point.y()+nodeHeight/2+13);
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    private static int layout(Node node,Map<String,List<Node>> children,Map<String,Point> positions,
                              int[] nextLeaf,int leafCount,int width,int top,int levelHeight) {
        List<Node> kids=children.getOrDefault(node.id(),List.of());
        int x;
        if(kids.isEmpty()) {
            x=(nextLeaf[0]++ + 1)*width/(leafCount+1);
        } else {
            int first=layout(kids.get(0),children,positions,nextLeaf,leafCount,width,top,levelHeight);
            int last=first;
            for(int i=1;i<kids.size();i++)last=layout(kids.get(i),children,positions,nextLeaf,leafCount,width,top,levelHeight);
            x=(first+last)/2;
        }
        int y=top+node.depth()*levelHeight;
        positions.put(node.id(),new Point(x,y));
        return x;
    }

    private static String abbreviate(int[] values,int low,int high) {
        StringBuilder text=new StringBuilder();
        int shown=Math.min(high,low+3);
        for(int i=low;i<=shown;i++) {
            if(text.length()>0)text.append(',');
            text.append(values[i]);
        }
        if(shown<high)text.append(",...");
        return text.toString();
    }

    private static int floorLog2(int value) {
        return 31-Integer.numberOfLeadingZeros(Math.max(1,value));
    }

    private static boolean contains(int[] values,int target) {
        for(int value:values)if(value==target)return true;
        return false;
    }

    private static String fit(FontMetrics metrics,String text,int width) {
        if(text==null || text.isEmpty())return "";
        String candidate=text;
        while(candidate.length()>1 && metrics.stringWidth(candidate)>width)
            candidate=candidate.substring(0,candidate.length()-1);
        return candidate.equals(text)?candidate:candidate.substring(0,Math.max(0,candidate.length()-1))+"…";
    }

    private static void drawCentered(Graphics2D g,String text,int x,int baseline) {
        g.drawString(text,x-g.getFontMetrics().stringWidth(text)/2,baseline);
    }

    private static void prepare(Graphics2D g,int width,int height) {
        g.setColor(Color.WHITE);g.fillRect(0,0,width,height);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }
}
