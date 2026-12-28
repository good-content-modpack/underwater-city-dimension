package com.goodcontent.underwatercity.planning;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;
import static com.goodcontent.underwatercity.planning.CityPlanner.*;
import static com.goodcontent.underwatercity.planning.MetropolisLayout.*;

/** Reproducible planning diagrams and piece-coordinate diagnostics, never a visual runtime verdict. */
public final class MetropolisReview {
    private MetropolisReview() {}
    private static String quote(String text) { return "\""+text.replace("\\","\\\\").replace("\"","\\\"")+"\""; }
    private static String point(Point p) { return "["+p.x()+","+p.y()+","+p.z()+"]"; }
    private static String box(Box b) { return "["+b.x0()+","+b.y0()+","+b.z0()+","+b.x1()+","+b.y1()+","+b.z1()+"]"; }
    private static String color(DistrictKind kind) {
        return switch(kind) { case CIVIC -> "#d8cda8";case RESIDENTIAL -> "#80b9ba";case MANUFACTURING -> "#ce986b";
            case UTILITIES -> "#9d9baf";case EXCHANGE -> "#9abb88";case EXTERIOR_WORKS -> "#bd817d"; };
    }
    static String svg(Layout l,int band) {
        StringBuilder s=new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"-380 -410 760 810\" width=\"1140\" height=\"1215\"><rect x=\"-380\" y=\"-410\" width=\"760\" height=\"810\" fill=\"#101d2b\"/><g font-family=\"sans-serif\" fill=\"#dde9ed\"><text x=\"-355\" y=\"-377\" font-size=\"19\">ABYSSAL METROPOLIS — Y="+band+"</text><text x=\"-355\" y=\"-352\" font-size=\"11\">Planning diagram, not a Minecraft render • "+l.id()+"</text>");
        Point c=l.center();
        for(District d:l.districts()) {
            double opacity=d.center().y()==band?1:.14;
            s.append("<g opacity=\"").append(opacity).append("\"><rect x=\"").append(d.bounds().x0()-c.x()).append("\" y=\"").append(d.bounds().z0()-c.z()).append("\" width=\"161\" height=\"177\" fill=\"none\" stroke=\"").append(color(d.kind())).append("\" stroke-dasharray=\"3 3\"/>");
            s.append("<text x=\"").append(d.bounds().x0()-c.x()+3).append("\" y=\"").append(d.bounds().z0()-c.z()-5).append("\" font-size=\"9\">").append(d.kind()).append(" • Y=").append(d.center().y()).append("</text>");
            for(Parcel p:d.parcels()) {
                Box b=p.bounds();
                s.append("<rect x=\"").append(b.x0()-c.x()).append("\" y=\"").append(b.z0()-c.z()).append("\" width=\"").append(b.x1()-b.x0()).append("\" height=\"").append(b.z1()-b.z0()).append("\" fill=\"").append(color(d.kind())).append("\"><title>").append(p.id()).append(" ").append(p.purpose()).append(" floors=").append(p.floors()).append("</title></rect>");
                s.append("<text x=\"").append(b.x0()-c.x()+2).append("\" y=\"").append(b.z0()-c.z()+8).append("\" font-size=\"5\" fill=\"#15212c\">").append(p.purpose()).append("</text>");
            }
            s.append("</g>");
        }
        for(Route r:l.routes()) if(r.from().y()==band&&r.to().y()==band) {
            s.append("<line x1=\"").append(r.from().x()-c.x()).append("\" y1=\"").append(r.from().z()-c.z()).append("\" x2=\"").append(r.to().x()-c.x()).append("\" y2=\"").append(r.to().z()-c.z()).append("\" stroke=\"").append(r.kind().equals("primary")?"#e4c269":"#b2dce8").append("\" stroke-width=\"3\"><title>").append(r.id()).append("</title></line>");
        }
        for(Point p:l.verticalShafts()) s.append("<circle cx=\"").append(p.x()-c.x()).append("\" cy=\"").append(p.z()-c.z()).append("\" r=\"6\" fill=\"#f5e7a0\"/><text x=\"").append(p.x()-c.x()+9).append("\" y=\"").append(p.z()-c.z()-8).append("\" font-size=\"8\">STAIRS / TRANSIT</text>");
        s.append("<text x=\"-355\" y=\"340\" font-size=\"11\">48 parcels • 6 districts • 3 vertical spines • ")
            .append((long) l.bounds().x1()-l.bounds().x0())
            .append("-block reserved urban envelope</text><text x=\"-355\" y=\"360\" font-size=\"10\">Gold: primary circulation • blue: district/frontage routes • dim: other depth bands</text></g></svg>\n");
        return s.toString();
    }
    private static void write(Path root,String name,String text) throws IOException {
        Files.writeString(root.resolve(name),text,StandardOpenOption.CREATE_NEW);
    }
    static void claimDestination(Path root) throws IOException {
        Files.createDirectories(root.getParent());
        Files.createDirectory(root);
    }
    public static void main(String[] args) throws Exception {
        if(args.length!=4) throw new IllegalArgumentException("Usage: MetropolisReview NEW_OUTPUT_DIRECTORY SEED REGION_X REGION_Z (diagrams only, no native verdict)");
        Path root=Path.of(args[0]).toAbsolutePath().normalize();
        // Never overwrite or partially replace an existing evidence bundle.
        if(Files.exists(root)) throw new IllegalArgumentException("Evidence destination already exists; choose a fresh directory: "+root);
        long seed=Long.parseLong(args[1]);int rx=Integer.parseInt(args[2]),rz=Integer.parseInt(args[3]);
        long t=System.nanoTime();MetropolisPlanner planner=new MetropolisPlanner(seed);MetropolisBlueprint b=planner.blueprint(rx,rz);Layout l=b.layout();
        claimDestination(root);
        for(int y:new int[]{0,64,128}) write(root,"plan-y"+y+".svg",svg(l,y));
        StringBuilder metadata=new StringBuilder("{\n  \"status\":\"candidate-skeleton-not-native-or-visually-accepted\",\n  \"generator_version\":12,\n  \"layout_schema\":1,\n  \"palette\":\"vanilla_core\",\n  \"seed\":"+seed+",\n  \"region\":["+rx+","+rz+"],\n  \"center\":"+point(l.center())+",\n  \"indexed_columns\":"+b.indexedColumns()+",\n  \"placement_count\":"+b.placements().size()+",\n  \"parcels\":[\n");
        metadata.append(l.parcels().stream().map(p->"    {\"id\":"+quote(p.id())+",\"purpose\":"+quote(p.purpose().name())+",\"bounds\":"+box(p.bounds())+",\"floors\":"+p.floors()+",\"entrance\":"+point(p.entrance())+"}").collect(Collectors.joining(",\n")));
        metadata.append("\n  ],\n  \"routes\":[\n");
        metadata.append(l.routes().stream().map(r->"    {\"id\":"+quote(r.id())+",\"kind\":"+quote(r.kind())+",\"from\":"+point(r.from())+",\"to\":"+point(r.to())+"}").collect(Collectors.joining(",\n")));
        metadata.append("\n  ],\n  \"public_rooms\":[\n");
        metadata.append(b.rooms().stream().map(r->"    {\"id\":"+quote(r.id())+",\"piece\":"+quote(r.pieceId())+",\"standing\":"+point(r.standing())+",\"purpose\":"+quote(r.purpose())+"}").collect(Collectors.joining(",\n")));
        metadata.append("\n  ]\n}\n");write(root,"plan.json",metadata.toString());
        write(root,"generation-seeds.json","{\"schema\":1,\"showcase\":"+GenerationSeeds.SHOWCASE+",\"all\":"+GenerationSeeds.all()+"}\n");
        StringBuilder placements=new StringBuilder("piece_placement_id\tx0\ty0\tz0\tx1\ty1\tz1\tmaterial\n");
        for(Placement p:b.placements()) {Box v=p.box();placements.append(p.id()).append('\t').append(v.x0()).append('\t').append(v.y0()).append('\t').append(v.z0()).append('\t').append(v.x1()).append('\t').append(v.y1()).append('\t').append(v.z1()).append('\t').append(p.material()).append('\n');}
        write(root,"placements.tsv",placements.toString());
        System.out.printf(Locale.ROOT,"Exported candidate diagrams and diagnostics: %s seed=%d region=%d,%d %.3fs. Not a Minecraft render or runtime verdict.%n",root,seed,rx,rz,(System.nanoTime()-t)/1e9);
    }
}
