package com.goodcontent.underwatercity.planning;

import java.util.*;
import static com.goodcontent.underwatercity.planning.MetropolisLayout.*;

/** Authored grammar: purpose drives massing, room program and facade rhythm, never palette-only labels. */
public record ArchitecturalProgram(String name, String groundRoom, String upperRoom, Roof roof,
                                   int facadeBay, boolean centralHall, boolean domestic, int crownHeight) {
    public enum Roof { TERRACED, SAWTOOTH, MONITOR, LOADING_SHED, TWIN_FLUES, SERVICE_CANOPY,
        ARCADE, CLOCK_CROWN, STATION_LANTERN, PANORAMIC, LOUVRED_TOWER, ATRIUM_LANTERN }
    public static ArchitecturalProgram of(Purpose purpose) {
        return switch(purpose) {
            case HOUSING -> new ArchitecturalProgram("Residential Court","apartment suite","shared kitchen / reading room",Roof.TERRACED,8,false,true,3);
            case WORKSHOP -> new ArchitecturalProgram("Fabrication Works","workbenches and tool bays","design office",Roof.SAWTOOTH,4,false,false,4);
            case FACTORY_HALL -> new ArchitecturalProgram("Assembly Hall","assembly nave","inspection gallery",Roof.MONITOR,8,true,false,6);
            case WAREHOUSE -> new ArchitecturalProgram("Freight Store","separated storage racks","dispatch desk",Roof.LOADING_SHED,8,false,false,3);
            case UTILITY_PLANT -> new ArchitecturalProgram("Waterworks","paired static plant vessels","control gallery",Roof.TWIN_FLUES,4,true,false,12);
            case MAINTENANCE_DEPOT -> new ArchitecturalProgram("Service Depot","repair bays","parts and staff room",Roof.SERVICE_CANOPY,4,false,false,3);
            case EXCHANGE_HALL -> new ArchitecturalProgram("Exchange Arcade","market stalls","records balcony",Roof.ARCADE,4,true,false,5);
            case CIVIC_HALL -> new ArchitecturalProgram("Civic Archive","public records hall","council chamber",Roof.CLOCK_CROWN,8,true,false,9);
            case STATION -> new ArchitecturalProgram("District Station","ticket and arrival concourse","route gallery",Roof.STATION_LANTERN,8,true,false,6);
            case OBSERVATION_GALLERY -> new ArchitecturalProgram("Ocean Observatory","panoramic viewing salon","survey library",Roof.PANORAMIC,4,false,false,3);
            case SERVICE_TOWER -> new ArchitecturalProgram("Service Stack","equipment vestibule","instrument floors",Roof.LOUVRED_TOWER,4,false,false,5);
            case PUBLIC_CONCOURSE -> new ArchitecturalProgram("Public Assembly","community atrium","meeting gallery",Roof.ATRIUM_LANTERN,8,true,false,6);
        };
    }
    public List<String> roomProgram() { return List.of(groundRoom,upperRoom); }
}
