package com.goodcontent.underwatercity.planning;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.goodcontent.underwatercity.planning.CityPlanner.*;

public final class MetropolisPlannerSafetyTest {
    record Run(int start, int end) {}

    public static void main(String[] args) throws Exception {
        panelAndServiceGapSpansAreTranslationInvariantAcrossNegativeCoordinates();
        aBlockedColdRegionDoesNotBlockWarmHitsAndSameKeyWorkIsCoalesced();
        failedRegionDoesNotPoisonTheCacheAndHitsKeepLruRetention();
        compactSeamMatchesFullRastersAndTheExactWaterOwnedMarks();
        compactColumnMatchesEveryFullRasterCellIncludingExplicitAir();
        System.out.println("Planner safety units: 5 passed");
    }

    private static void panelAndServiceGapSpansAreTranslationInvariantAcrossNegativeCoordinates() {
        for (int translation : new int[]{-40, -6, 0, 16}) {
            var panel = new ArrayList<Run>();
            var gaps = new ArrayList<Run>();
            var postOffsets = List.of(1, 7);
            MetropolisBlueprint.columnRuns(translation, translation + 9,
                x -> !postOffsets.contains(x - translation), (x0,x1) -> panel.add(new Run(x0-translation,x1-translation)));
            MetropolisBlueprint.columnRuns(translation, translation + 9,
                x -> x - translation >= 2 && x - translation < 8, (x0,x1) -> gaps.add(new Run(x0-translation,x1-translation)));
            assertEquals(List.of(new Run(0,1), new Run(2,7), new Run(8,9)), panel);
            assertEquals(List.of(new Run(2,8)), gaps);
        }
        var empty = new ArrayList<Run>();
        MetropolisBlueprint.columnRuns(-10, -10, x -> { fail("empty span must not inspect a column"); return true; },
                (x0,x1) -> empty.add(new Run(x0,x1)));
        assertTrue(empty.isEmpty());
    }

    private static void aBlockedColdRegionDoesNotBlockWarmHitsAndSameKeyWorkIsCoalesced() throws Exception {
        var cache = new RegionPlanCache<String, Object>(4, 2);
        var warm = new Object();
        var cold = new Object();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var duplicateBuilds = new AtomicInteger();
        var executor = Executors.newFixedThreadPool(3);
        cache.get("warm", key -> warm);
        try {
            var first = executor.submit(() -> cache.get("cold", key -> {
                entered.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("unit latch timed out");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                return cold;
            }));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            var same = executor.submit(() -> cache.get("cold", key -> { duplicateBuilds.incrementAndGet(); return new Object(); }));
            var hit = executor.submit(() -> cache.get("warm", key -> fail("unexpected warm cache miss")));
            assertSame(warm, hit.get(5, TimeUnit.SECONDS));
            assertFalse(first.isDone());
            release.countDown();
            assertSame(cold, first.get(5, TimeUnit.SECONDS));
            assertSame(cold, same.get(5, TimeUnit.SECONDS));
            assertEquals(0, duplicateBuilds.get());
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    private static void failedRegionDoesNotPoisonTheCacheAndHitsKeepLruRetention() {
        var cache = new RegionPlanCache<String, String>(2, 1);
        try {
            cache.get("bad", key -> { throw new IllegalArgumentException(); });
            fail("cold build failure was swallowed");
        } catch (IllegalArgumentException expected) { /* Next attempt must be able to retry. */ }
        assertEquals("recovered", cache.get("bad", key -> "recovered"));
        cache.get("second", key -> key);
        assertEquals("recovered", cache.get("bad", key -> fail("cached recovery was lost")));
        cache.get("third", key -> key);
        assertEquals(2, cache.size());
        assertEquals("rebuilt", cache.get("second", key -> "rebuilt"));
    }

    private static void compactSeamMatchesFullRastersAndTheExactWaterOwnedMarks() {
        record Chunk(int x, int z) {}
        int cx=-2,cz=-3,y=62;
        var empty=new ChunkPlan(List.of());
        var neighbors=Map.of(
            new Chunk(cx-1,cz),new ChunkPlan(List.of(
                cell(cx-1,cz,15,y,2,Material.SEA_WATER),cell(cx-1,cz,15,y,2,Material.WALL),
                cell(cx-1,cz,14,y,7,Material.GLASS))),
            new Chunk(cx+1,cz),new ChunkPlan(List.of(cell(cx+1,cz,0,y,6,Material.AIR))),
            new Chunk(cx,cz-1),new ChunkPlan(List.of(cell(cx,cz-1,9,y,15,Material.GLASS))),
            new Chunk(cx,cz+1),new ChunkPlan(List.of(
                cell(cx,cz+1,11,y,0,Material.WALL),cell(cx,cz+1,10,y,0,Material.WALL),
                cell(cx,cz+1,10,y,0,Material.SEA_WATER))));
        var self=empty.rasterize(cx,cz);
        var reference=FluidInterfaces.sources(cx,cz,self,(x,z) -> neighbors.get(new Chunk(x,z)).rasterize(x,z));
        var actual=FluidInterfaces.sourcesFromBorders(cx,cz,self,(x,z,border) -> {
            var line=neighbors.get(new Chunk(x,z)).rasterizeBorder(x,z,border);
            assertEquals(16*(MAX_Y-MIN_Y),line.length);
            return line;
        });
        var expected=new BitSet();
        expected.set(index(0,y,2));expected.set(index(15,y,6));expected.set(index(9,y,0));expected.set(index(11,y,15));
        assertEquals(expected,reference);
        assertEquals(expected,actual);
    }

    private static void compactColumnMatchesEveryFullRasterCellIncludingExplicitAir() {
        int cx = -3, cz = -1, x0 = cx * 16, z0 = cz * 16;
        var plan = new ChunkPlan(List.of(
            new Placement("wall", new Box(x0 - 1, -3, z0 + 1, x0 + 8, 5, z0 + 9), Material.WALL),
            new Placement("clear", new Box(x0, -2, z0 + 2, x0 + 6, 3, z0 + 6), Material.AIR),
            new Placement("post", new Box(x0 + 1, 0, z0 + 3, x0 + 2, 8, z0 + 4), Material.FRAME)));
        var full = plan.rasterize(cx, cz);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            byte[] traced = plan.rasterizeColumn(x0 + x, z0 + z);
            assertEquals(MAX_Y - MIN_Y, traced.length);
            for (int y = MIN_Y; y < MAX_Y; y++) assertEquals(full[index(x, y, z)], traced[y - MIN_Y]);
        }
        assertEquals((byte) Material.AIR.ordinal(), plan.rasterizeColumn(x0 + 1, z0 + 3)[-1 - MIN_Y]);
        assertEquals((byte) -1, plan.rasterizeColumn(x0 + 15, z0 + 15)[-1 - MIN_Y]);
    }

    private static Placement cell(int chunkX,int chunkZ,int localX,int y,int localZ,Material material) {
        int x=chunkX*16+localX,z=chunkZ*16+localZ;
        return new Placement("unit-cell",new Box(x,y,z,x+1,y+1,z+1),material);
    }

    private static <T> T fail(String message) { throw new AssertionError(message); }
    private static void assertEquals(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected,actual)) fail("Expected " + expected + ", got " + actual);
    }
    private static void assertSame(Object expected, Object actual) {
        if (expected != actual) fail("Cache must return the identical value");
    }
    private static void assertTrue(boolean condition) { if (!condition) fail("Expected true"); }
    private static void assertFalse(boolean condition) { if (condition) fail("Expected false"); }
}
