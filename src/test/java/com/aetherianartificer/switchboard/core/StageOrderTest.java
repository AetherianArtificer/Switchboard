package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Ranks;
import com.aetherianartificer.switchboard.api.v1.Stage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StageOrderTest {

    private static Stage stage(String id, int rank) {
        return Stage.builder(id).rank(rank).build();
    }

    private static List<String> ids(StageOrder.Result result) {
        return result.order().stream().map(Stage::id).toList();
    }

    private static List<Stage> collection() {
        return List.of(
                stage("townstead", Ranks.PEOPLE),
                stage("abouttime", Ranks.TIME_AND_WORLD),
                stage("bitofamess", Ranks.WORLD_SYSTEMS),
                stage("warstead", Ranks.CONFLICT),
                stage("letstalk", Ranks.PEOPLE),
                stage("merriment", Ranks.FLAVOR),
                stage("maladiesandremedies", Ranks.WORLD_SYSTEMS));
    }

    @Test
    void rankThenIdOrdersTheCollection() {
        assertEquals(List.of("abouttime", "letstalk", "townstead", "bitofamess", "maladiesandremedies", "warstead", "merriment"),
                ids(StageOrder.sort(collection())));
    }

    @Test
    void registrationOrderNeverMatters() {
        List<String> expected = ids(StageOrder.sort(collection()));
        Random random = new Random(42);
        for (int i = 0; i < 50; i++) {
            List<Stage> shuffled = new ArrayList<>(collection());
            Collections.shuffle(shuffled, random);
            assertEquals(expected, ids(StageOrder.sort(shuffled)));
        }
    }

    @Test
    void afterBeatsRank() {
        // Rank alone would put abouttime first; a constraint puts it after townstead.
        Stage abouttime = Stage.builder("abouttime").rank(Ranks.TIME_AND_WORLD).after("townstead").build();
        StageOrder.Result result = StageOrder.sort(List.of(abouttime, stage("townstead", Ranks.PEOPLE)));
        assertEquals(List.of("townstead", "abouttime"), ids(result));
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    void beforeBeatsRank() {
        Stage warstead = Stage.builder("warstead").rank(Ranks.CONFLICT).before("abouttime").build();
        assertEquals(List.of("warstead", "abouttime"), ids(StageOrder.sort(List.of(stage("abouttime", Ranks.TIME_AND_WORLD), warstead))));
    }

    @Test
    void constraintsOnMissingStagesAreIgnored() {
        Stage townstead = Stage.builder("townstead").rank(Ranks.PEOPLE).after("not_installed").before("also_missing").build();
        StageOrder.Result result = StageOrder.sort(List.of(townstead));
        assertEquals(List.of("townstead"), ids(result));
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    void aConstrainedStageStillWaitsItsTurnByRank() {
        // c must follow a; b has no constraint and the lowest rank after a.
        Stage a = stage("a", 10);
        Stage b = stage("b", 20);
        Stage c = Stage.builder("c").rank(5).after("a").build();
        assertEquals(List.of("a", "c", "b"), ids(StageOrder.sort(List.of(a, b, c))));
    }

    @Test
    void loopsAreBrokenTheSameWayEveryTime() {
        Stage a = Stage.builder("a").rank(100).after("b").build();
        Stage b = Stage.builder("b").rank(100).after("a").build();
        Stage z = stage("z", 50);
        StageOrder.Result first = StageOrder.sort(List.of(a, b, z));
        StageOrder.Result second = StageOrder.sort(List.of(b, z, a));
        assertEquals(List.of("z", "a", "b"), ids(first));
        assertEquals(ids(first), ids(second));
        assertFalse(first.warnings().isEmpty());
    }

    @Test
    void packCanReRankAndHide() {
        StageOrder.Result result = StageOrder.sort(collection(), Map.of("warstead", 50), Set.of("merriment", "letstalk"));
        assertEquals(List.of("warstead", "abouttime", "townstead", "bitofamess", "maladiesandremedies"), ids(result));
    }

    @Test
    void duplicateIdsKeepOne() {
        StageOrder.Result result = StageOrder.sort(List.of(stage("a", 1), stage("a", 2)));
        assertEquals(1, result.order().size());
        assertFalse(result.warnings().isEmpty());
    }

    @Test
    void zeroOneAndAHundredStages() {
        assertTrue(StageOrder.sort(List.of()).order().isEmpty());
        assertEquals(List.of("solo"), ids(StageOrder.sort(List.of(stage("solo", 0)))));
        List<Stage> many = new ArrayList<>();
        for (int i = 0; i < 100; i++) many.add(stage(String.format("mod%03d", 99 - i), i % 5));
        List<String> order = ids(StageOrder.sort(many));
        assertEquals(100, order.size());
        assertEquals(100, Set.copyOf(order).size());
        // Everything of rank 0 first, alphabetically: mod099 has rank 0 (i=0), mod094 (i=5), ...
        assertEquals("mod004", order.get(0));
    }
}
