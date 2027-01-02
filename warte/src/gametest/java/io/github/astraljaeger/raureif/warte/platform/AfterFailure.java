package io.github.astraljaeger.raureif.warte.platform;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;

/**
 * Cleans up if a test fails that goes on for several ticks. Many tests build in the middle of the same chunk, so they would fail
 * too below what it leaves behind.
 */
record AfterFailure(Runnable cleanUp) implements GameTestListener {
    static void run(GameTestHelper helper, Runnable cleanUp) {
        helper.testInfo.addListener(new AfterFailure(cleanUp));
    }

    @Override
    public void testStructureLoaded(GameTestInfo test) {}

    @Override
    public void testPassed(GameTestInfo test, GameTestRunner runner) {}

    @Override
    public void testFailed(GameTestInfo test, GameTestRunner runner) {
        cleanUp.run();
    }

    @Override
    public void testAddedForRerun(GameTestInfo old, GameTestInfo next, GameTestRunner runner) {}
}
