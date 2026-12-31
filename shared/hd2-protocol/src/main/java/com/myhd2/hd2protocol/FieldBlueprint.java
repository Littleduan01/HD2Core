package com.myhd2.hd2protocol;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Generator 2's immutable, loader-independent geometry contract. Keep the two module copies equal.
 * The Worker samples the basalt datum. All other fields are reproducible from identity and template.
 * Positions use feet Y, including escort stops. The padY in the wire format is one block below.
 */
public final class FieldBlueprint {
    public static final List<String> POIS = List.of("outpost-bunker","wilderness-hut","supply-station","transport-wreck");
    public static final int FORK = 3, STOP = 41;
    public static final int NEST_RADIUS = 34;
    public final UUID layout;
    public final String template;
    public final long seed;
    public final int centerX, roadZ, roadY;
    public final Point spawn, extraction;
    public final List<Node> nodes;
    public final List<Point> landmarks;
    public final Map<String,List<Point>> routes;

    public record Point(int x, int y, int z) {
        public String site() { return "{\"x\":" + x + ",\"padY\":" + (y-1) + ",\"z\":" + z + "}"; }
        public String triple() { return "[" + x + "," + y + "," + z + "]"; }
        public Point offset(int dx, int dy, int dz) { return new Point(x+dx, y+dy, z+dz); }
    }

    public record Node(String slot, Point point, String variant, String requires, int k, boolean north) {
        public boolean primary() { return !slot.startsWith("S"); }
        public boolean nest() { return variant.startsWith("N"); }
        public int front() { return north ? -1 : 1; }
        public int radius() { return nest() ? NEST_RADIUS : primary() ? 14 : 16; }
        public int lip() { return variant.equals("N06") ? 8 : variant.equals("N01") ? 4 : 0; }
        public String json() {
            String needs = requires.chars().mapToObj(c -> "\"" + (char)c + "\"")
                    .collect(Collectors.joining(",", "[", "]"));
            return "{\"slotId\":\""+slot+"\",\"definitionId\":\"hd2objectives:field_"
                    +(primary()?"main":"side")+"\",\"category\":\""+(primary()?"primary":"secondary")
                    +"\",\"x\":"+point.x+",\"anchorY\":"+point.y+",\"z\":"+point.z
                    +",\"facing\":\""+(north?"north":"south")+"\",\"variant\":\""+variant
                    +"\",\"requires\":"+needs+",\"k\":"+k+"}";
        }
    }

    public FieldBlueprint(UUID layout, String template, long seed, int roadY) {
        if (layout.equals(new UUID(0,0)) || roadY < 72 || roadY > 92)
            throw new IllegalArgumentException("invalid field datum");
        this.layout = layout;
        this.template = template;
        this.seed = seed;
        this.roadY = roadY;
        var random = new SplittableRandom(seed ^ 0x4649454c4402L);
        centerX = random.nextInt(-12,13);
        roadZ = random.nextInt(-9,10);
        Point origin = new Point(centerX, roadY+1, roadZ);
        spawn = origin.offset(0, template.equals("M04") ? 3 : 0, 188);
        extraction = origin.offset(184, 1, -154);
        int left = random.nextInt(-114,-98), right = random.nextInt(99,115);
        int near = random.nextInt(100,119), far = -random.nextInt(100,119);
        var list = new ArrayList<Node>();
        String low, high;
        switch (template) {
            case "M02" -> {
                list.add(main("A",left,0,near,"coolant","",0));
                list.add(main("B",right,0,near,"turbine","",0));
                list.add(main("C",0,0,far,"grid","AB",2));
                low="S03"; high="S04";
            }
            case "M03" -> {
                list.add(main("A",left,0,near,"camp_west","",0));
                list.add(main("B",right,0,near,"camp_east","",0));
                list.add(main("C",0,0,far,"rally","AB",1));
                low="S09"; high="S10";
            }
            case "M04" -> {
                list.add(main("A",0,3,132,"garage","",0));
                list.add(main("B",-100,0,0,"repair_west","A",1));
                list.add(main("C",100,0,0,"repair_east","A",1));
                list.add(main("D",0,3,-132,"relay","BC",1));
                low="S11"; high="S12";
            }
            case "M05" -> {
                int flow = seed >= 0 ? 1 : -1;
                list.add(main("A",-62,6,flow*140,"observation","",0));
                list.add(main("B",-62,flow*2,50,"sluice_south","A",1));
                list.add(main("C",-62,-flow*2,-50,"sluice_north","A",1));
                list.add(main("D",-62,-6,-flow*140,"outfall","BC",2));
                low="S13"; high="S14";
            }
            case "M06" -> {
                list.add(main("A",left,0,near,"wreck","",0));
                list.add(main("B",0,0,far,"decoder","A",1));
                list.add(main("C",right,0,near,"uplink","B",1));
                low="S05"; high="S06";
            }
            case "M07" -> {
                list.add(main("A",left,3,near,"barometer","",0));
                list.add(main("B",right,4,near,"wind_gauge","",0));
                list.add(main("C",0,2,far,"sampler","",0));
                low="S15"; high="S16";
            }
            case "M08" -> {
                int first = random.nextInt(10);
                list.add(main("A",left,0,near,nest(first),"",0));
                list.add(main("B",right,0,near,nest((first+3)%10),"",0));
                list.add(main("C",0,0,far,nest((first+7)%10),"AB",2));
                low="S07"; high="S08";
            }
            case "M09" -> {
                list.add(main("A",left,0,near,"light","",0));
                list.add(main("B",left,0,far,"mirror_west","A",1));
                list.add(main("C",right,0,far,"mirror_east","B",1));
                list.add(main("D",right,0,near,"receiver","C",1));
                low="S17"; high="S18";
            }
            case "M10" -> {
                list.add(main("A",left,0,near,"archive_west","",0));
                list.add(main("B",right,0,near,"archive_east","",0));
                list.add(main("C",0,0,far,"vault","AB",2));
                low="S19"; high="S20";
            }
            default -> throw new IllegalArgumentException("unsupported operation template");
        }
        list.add(new Node(low, origin.offset(-190,0,random.nextInt(68,85)), low, "",0,true));
        list.add(new Node(high,origin.offset(190,0,random.nextInt(68,85)), high,"",0,true));
        nodes = List.copyOf(list);
        // Four small, independent POIs. No landmark can occupy the protected Pelican approach.
        landmarks = List.of(origin.offset(-108,0,-211),origin.offset(106,0,-211),
                origin.offset(-108,0,211),origin.offset(106,0,211));
        var paths = new LinkedHashMap<String,List<Point>>();
        switch (template) {
            case "M03" -> {
                for (int i=0;i<2;i++) {
                    Point camp=list.get(i).point.offset(4,0,0), end=list.get(2).point.offset(4,0,0);
                    paths.put(list.get(i).slot,List.of(camp,new Point(camp.x,camp.y,roadZ),
                            new Point(end.x,end.y,roadZ),end));
                }
            }
            case "M04" -> {
                paths.put("B",escort(-1));
                paths.put("C",escort(1));
            }
            case "M05" -> {
                var ordered = seed >= 0 ? List.of(0,1,2,3) : List.of(0,2,1,3);
                paths.put("channel", ordered.stream().map(i->nodes.get(i).point.offset(5,-1,0)).toList());
            }
            case "M08" -> {
                for (Node n : nodes) if (n.nest()) {
                    int w=n.slot.equals("C") ? 10 : 5;
                    paths.put(n.slot,List.of(n.point.offset(-w,0,n.front()*12),n.point.offset(w,0,n.front()*12)));
                }
            }
            case "M09" -> paths.put("beam", nodes.stream().filter(Node::primary)
                    .map(n->n.point.offset(0,4,0)).toList());
            default -> {}
        }
        routes = Collections.unmodifiableMap(paths);
    }

    private Node main(String slot,int x,int y,int z,String variant,String dependencies,int k) {
        return new Node(slot,new Point(centerX+x,roadY+1+y,roadZ+z),variant,dependencies,k,z>=0);
    }

    private static String nest(int n) { return n==9 ? "N10" : "N0"+(n+1); }

    public static int rise(int z) { return Math.clamp((Math.abs((long)z)-36)/12,0,3); }

    private List<Point> escort(int sign) {
        var line=new ArrayList<Point>(STOP*2+1);
        for(int z:new int[]{132,128,123,118})
            line.add(new Point(centerX+6,roadY+1+rise(z),roadZ+z));
        for(int i=1;i<=36;i++) {
            double t=i/36d;
            int x=(int)Math.round(100*t*t*(3-2*t)), z=118-3*i;
            line.add(new Point(centerX+6+sign*x,roadY+1+rise(z),roadZ+z));
        }
        line.add(new Point(centerX+6+100*sign,roadY+1,roadZ+5));
        line.add(new Point(centerX+6+100*sign,roadY+1,roadZ));
        for(int i=STOP-1;i>=0;i--) {
            Point p=line.get(i);
            line.add(new Point(p.x,p.y,2*roadZ-p.z));
        }
        return List.copyOf(line);
    }

    public String json() {
        var road = routes.entrySet().stream().map(e -> "\"" + e.getKey() + "\":"
                + e.getValue().stream().map(Point::triple).collect(Collectors.joining(",","[","]")))
                .collect(Collectors.joining(",","{","}"));
        var pois = new ArrayList<String>();
        for(int i=0;i<landmarks.size();i++) pois.add("{\"id\":\""+POIS.get(i)+"\",\"anchor\":"+landmarks.get(i).site()+"}");
        return "{\"template\":\""+template+"\",\"templateVersion\":1,\"generatorVersion\":2,\"layoutId\":\""+layout
                +"\",\"layoutSeed\":"+seed+",\"mapPreset\":\"STANDARD\",\"mapRadius\":256,\"centerX\":0.5,\"centerZ\":0.5"
                +",\"dropZone\":"+spawn.site()+",\"extractionSite\":"+extraction.site()+",\"objectives\":"
                +nodes.stream().map(Node::json).collect(Collectors.joining(",","[","]"))
                +",\"roadX\":"+centerX+",\"roadY\":"+roadY+",\"roadZ\":"+roadZ
                +",\"walkHalfWidth\":8,\"flight\":[26,64,41],\"routes\":"+road
                +(template.equals("M04")?",\"escort\":[3,41,5,5]":"")
                +",\"landmarks\":["+String.join(",",pois)+"]}";
    }
}
