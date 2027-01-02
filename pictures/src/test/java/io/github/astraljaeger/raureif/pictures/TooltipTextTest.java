package io.github.astraljaeger.raureif.pictures;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TooltipTextTest {
    private static final TooltipText GOGGLES = new TooltipText(List.of(
            "    Kinetic Stats:", "    Gives 2.4 of 3.0 kW of heat", "    Enough. The room gets ", "    to the target."));

    @Test
    void aTextIsFoundWithItsNumbersAndOverSeveralLines() {
        assertTrue(GOGGLES.says("Gives %1$s of %2$s kW of heat"));
        assertTrue(GOGGLES.says("Enough. The room gets to the target."));
    }

    @Test
    void anotherTextIsNot() {
        assertFalse(GOGGLES.says("Takes away %1$s of %2$s kW of heat"));
        assertFalse(GOGGLES.says("Too slow. At %1$s RPM it is enough."));
        assertFalse(new TooltipText(List.of()).says("Kinetic Stats:"));
    }
}
