package com.myhd2.hd2core.mission;

import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import com.myhd2.hd2protocol.FieldBlueprint;

/** Exact template allowlist. The Worker and Core reconstruct all geometry independently. */
public record OperationPlan(UUID layoutId, String template, int version, String digest,
                            Map<String,String> variants, Map<String,List<Waypoint>> routes) {
    public record Waypoint(int x, int y, int z) {}

    public OperationPlan {
        variants=Map.copyOf(variants);
        var paths=new HashMap<String,List<Waypoint>>();
        routes.forEach((key,line)->paths.put(key,List.copyOf(line)));
        routes=Map.copyOf(paths);
    }

    public OperationPlan(UUID layoutId, String template, int version, String digest) {
        this(layoutId,template,version,digest,Map.of(),Map.of());
    }
    public String variant(String slot) {
        int i=SLOTS.indexOf(slot);
        return "M01".equals(template) && i>=0 ? VARIANTS.get(i) : variants.getOrDefault(slot,"");
    }
    public List<Waypoint> route(String key) { return routes.getOrDefault(key,List.of()); }
    public int forkIndex() { return "M04".equals(template) ? FieldBlueprint.FORK : -1; }
    public int stopIndex(String branch) {
        return "M04".equals(template) && routes.containsKey(branch) ? FieldBlueprint.STOP : -1;
    }
    /** Feet level of the graded escort lane, including the bridge and bank transitions. */
    public int roadY(String branch, int x, int z) {
        int stop=stopIndex(branch);
        if(stop<0) throw new IllegalArgumentException("unknown escort branch");
        Waypoint p=route(branch).get(stop);
        return p.y()+FieldBlueprint.rise(z-p.z());
    }
    private static final List<String> SLOTS=List.of("A","B","C","D","S01","S02");
    private static final List<String> TYPES=List.of("echo_station","echo_station","echo_station",
            "echo_recorder","sector_receiver","cargo_crane");
    private static final List<String> VARIANTS=List.of("station","station","station","N01","receiver","crane");
    private static final List<String> POIS=List.of("outpost-bunker","wilderness-hut","supply-station","transport-wreck");

    static OperationPlan validate(JsonObject envelope) {
        require(envelope.size()==4,"envelope");
        JsonObject p=envelope.getAsJsonObject("plan");
        String digest=envelope.get("layoutDigest").getAsString();
        try {
            byte[] raw=p.toString().getBytes(StandardCharsets.UTF_8);
            require(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw)).equals(digest),"digest");
        } catch(NoSuchAlgorithmException impossible) {throw new AssertionError(impossible);}
        String template=p.get("template").getAsString();
        require(num(p,"templateVersion")==1 && num(p,"generatorVersion")==("M01".equals(template)?1:2),"template");
        UUID layout=UUID.fromString(p.get("layoutId").getAsString());
        require(!layout.equals(new UUID(0,0)) && layout.toString().equals(p.get("layoutId").getAsString()),"layout id");
        require(p.get("layoutSeed").getAsBigDecimal().longValueExact()==
                mix(layout.getMostSignificantBits()^mix(layout.getLeastSignificantBits())),"layout seed");
        if(!"M01".equals(template)) {
            var expected=new FieldBlueprint(layout,template,p.get("layoutSeed").getAsLong(),num(p,"roadY"));
            // Also rejects altered IDs, duplicate slots, dependency cycles, geometry changes,
            // invalid paths or leaked scenery even if the wire digest has been recomputed.
            require(expected.json().equals(p.toString()),"field geometry");
            var variants=new LinkedHashMap<String,String>();
            for(var n:expected.nodes) variants.put(n.slot(),n.variant());
            var routes=new LinkedHashMap<String,List<Waypoint>>();
            expected.routes.forEach((key,points)->routes.put(key,points.stream()
                    .map(point->new Waypoint(point.x(),point.y(),point.z())).toList()));
            return new OperationPlan(layout,template,1,digest,variants,routes);
        }
        JsonArray nodes=p.getAsJsonArray("objectives");
        require(nodes.size()==SLOTS.size() && !p.has("sceneryDevices"),"slot count");
        int roadZ=num(p,"roadZ"),roadY=num(p,"roadY");
        var lanes=p.getAsJsonArray("lanes");
        require(Math.abs((long)roadZ)<=15 && roadY>=68 && roadY<=92 && lanes.size()==8,"roads");
        var parcels=new HashSet<Integer>();
        for(int i=0;i<8;i++) {
            boolean spawn=i==0, exit=i==7, ring=i==4;
            JsonObject site=spawn?p.getAsJsonObject("dropZone"):exit?p.getAsJsonObject("extractionSite")
                    :nodes.get(i-1).getAsJsonObject();
            int x=num(site,"x"), z=num(site,"z");
            int y=num(site,spawn||exit?"padY":"anchorY");
            require(x>=-192 && x<=192 && Math.abs((long)z)>=105 && Math.abs((long)z)<=145
                    && y>=55 && y<=112,"site bounds");
            int col=(x+240)/120;
            require(Math.abs(x-(col*120-180))<=12 && parcels.add(col+(z>0?4:0)),"parcel overlap");
            require((!spawn || z>0) && (!exit || z<0),"approach");
            if(!spawn && !exit) {
                String slot=SLOTS.get(i-1);
                require(site.size()==10 && site.get("slotId").getAsString().equals(slot)
                        && site.get("definitionId").getAsString().equals("hd2objectives:"+TYPES.get(i-1))
                        && site.get("variant").getAsString().equals(VARIANTS.get(i-1))
                        && site.get("category").getAsString().equals(i<=4?"primary":"secondary")
                        && site.get("facing").getAsString().equals(z>0?"north":"south"),"definition "+slot);
                require(num(site,"k")== (ring?2:0) && site.getAsJsonArray("requires").toString()
                        .equals(ring?"[\"A\",\"B\",\"C\"]":"[]"),"dependency "+slot);
            }
            int endZ=z-Integer.signum(z)*(spawn?12:exit?28:ring?32:7);
            int endY=y+(spawn?0:ring?4:-1);
            var l=lanes.get(i).getAsJsonArray();
            require(l.size()==3 && integer(l.get(0))==x && integer(l.get(1))==endY
                    && integer(l.get(2))==endZ && Math.abs(endZ-roadZ)>=4*Math.abs(endY-roadY)+12,"unreachable lane");
        }
        JsonArray landmarks=p.getAsJsonArray("landmarks");
        require(landmarks.size()==4,"POIs");
        for(int i=0;i<4;i++) {
            var l=landmarks.get(i).getAsJsonObject();
            var a=l.getAsJsonObject("anchor");
            long x=num(a,"x")*(i%2==0?-1L:1L),z=num(a,"z")*(i<2?-1L:1L);
            require(POIS.get(i).equals(l.get("id").getAsString()) && x>=116 && x<=124 && z>=211 && z<=221,"POI sector");
        }
        return new OperationPlan(layout,"M01",1,digest);
    }

    private static long mix(long value) {
        value=(value^(value>>>30))*0xbf58476d1ce4e5b9L;
        value=(value^(value>>>27))*0x94d049bb133111ebL;
        return value^(value>>>31);
    }
    private static int num(JsonObject object,String key) { return integer(object.get(key)); }
    private static int integer(JsonElement value) {
        require(value!=null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber(),"number");
        return value.getAsBigDecimal().intValueExact();
    }
    private static void require(boolean ok,String why) {
        if(!ok) throw new IllegalArgumentException("Invalid operation layout: "+why);
    }
}
